import { deflateSync } from 'node:zlib';

const BASE_URL = (process.env.VITE_API_BASE_URL || 'http://localhost:8080').replace(/\/$/, '');

async function request(path, { method = 'GET', token, body, formData } = {}) {
  const headers = { 'X-Correlation-Id': crypto.randomUUID() };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  if (!formData && body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  const resp = await fetch(`${BASE_URL}${path}`, {
    method,
    headers,
    body: formData ?? (body !== undefined ? JSON.stringify(body) : undefined),
  });
  const text = await resp.text();
  const data = text ? JSON.parse(text) : null;
  return { status: resp.status, ok: resp.ok, data };
}

async function ensureUser(email, password, fullName, phone) {
  const loginFirst = await request('/api/public/auth/login', {
    method: 'POST',
    body: { email, password },
  });
  if (loginFirst.ok) {
    return loginFirst.data;
  }
  const reg = await request('/api/public/auth/register', {
    method: 'POST',
    body: { email, password, fullName, phone },
  });
  if (!reg.ok && reg.status !== 409) {
    throw new Error(`Register failed for ${email}: ${JSON.stringify(reg.data)}`);
  }
  if (reg.data?.verificationToken) {
    await request('/api/public/auth/verify-email', {
      method: 'POST',
      body: { token: reg.data.verificationToken },
    });
  }
  const login = await request('/api/public/auth/login', {
    method: 'POST',
    body: { email, password },
  });
  if (!login.ok) {
    throw new Error(`Login failed for ${email}: ${JSON.stringify(login.data)}`);
  }
  return login.data;
}

function parseHexRgb(hex) {
  const clean = hex.replace('#', '');
  return [
    parseInt(clean.slice(0, 2), 16),
    parseInt(clean.slice(2, 4), 16),
    parseInt(clean.slice(4, 6), 16),
  ];
}

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) {
    c ^= buf[i];
    for (let k = 0; k < 8; k++) {
      c = (c >>> 1) ^ (c & 1 ? 0xedb88320 : 0);
    }
  }
  return (c ^ 0xffffffff) >>> 0;
}

function pngChunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length, 0);
  const typeBuf = Buffer.from(type, 'ascii');
  const crcBuf = Buffer.alloc(4);
  crcBuf.writeUInt32BE(crc32(Buffer.concat([typeBuf, data])), 0);
  return Buffer.concat([len, typeBuf, data, crcBuf]);
}

function makeProductPng(bg1, bg2, accent) {
  const width = 480;
  const height = 360;
  const c1 = parseHexRgb(bg1);
  const c2 = parseHexRgb(bg2);
  const acc = parseHexRgb(accent);
  const stride = 1 + width * 3;
  const raw = Buffer.alloc(stride * height);

  for (let y = 0; y < height; y++) {
    const rowStart = y * stride;
    raw[rowStart] = 0;
    for (let x = 0; x < width; x++) {
      const t = (x / width + y / height) * 0.5;
      let r = Math.round(c1[0] + (c2[0] - c1[0]) * t);
      let g = Math.round(c1[1] + (c2[1] - c1[1]) * t);
      let b = Math.round(c1[2] + (c2[2] - c1[2]) * t);

      const inCard = x >= 44 && x < width - 44 && y >= 44 && y < height - 44;
      const inBar = x >= 72 && x < 168 && y >= 76 && y < 86;
      const dx = x - 340;
      const dy = y - 220;
      const inCircle = dx * dx + dy * dy <= 52 * 52;
      const inDot = (x - 108) * (x - 108) + (y - 225) * (y - 225) <= 28 * 28;
      const inTextLine1 = x >= 72 && x < 245 && y >= 115 && y < 131;
      const inTextLine2 = x >= 72 && x < 210 && y >= 148 && y < 158;

      if (inCard) {
        r = Math.round(r * 0.14 + 255 * 0.86);
        g = Math.round(g * 0.14 + 255 * 0.86);
        b = Math.round(b * 0.14 + 255 * 0.86);
      }
      if (inCircle) {
        r = Math.round(r * 0.82 + acc[0] * 0.18);
        g = Math.round(g * 0.82 + acc[1] * 0.18);
        b = Math.round(b * 0.82 + acc[2] * 0.18);
      }
      if (inBar || inDot) {
        [r, g, b] = acc;
      } else if (inTextLine1) {
        r = 15;
        g = 23;
        b = 42;
      } else if (inTextLine2) {
        r = 100;
        g = 116;
        b = 139;
      }

      const px = rowStart + 1 + x * 3;
      raw[px] = r;
      raw[px + 1] = g;
      raw[px + 2] = b;
    }
  }

  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8;
  ihdr[9] = 2;
  const sig = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
  return Buffer.concat([
    sig,
    pngChunk('IHDR', ihdr),
    pngChunk('IDAT', deflateSync(raw)),
    pngChunk('IEND', Buffer.alloc(0)),
  ]);
}

async function uploadPng(token, filename, pngBuffer) {
  const form = new FormData();
  const blob = new Blob([pngBuffer], { type: 'image/png' });
  form.append('file', blob, filename);
  const res = await request('/api/media/upload', { method: 'POST', token, formData: form });
  if (!res.ok) {
    throw new Error(`Upload ${filename} failed: ${JSON.stringify(res.data)}`);
  }
  return res.data.url;
}

async function ensureSeller(adminToken, email, password, fullName, shopInfo) {
  let auth = await ensureUser(email, password, fullName, shopInfo.phone);
  if (!auth.user.roles.includes('SELLER')) {
    const myApps = await request('/api/seller-applications/me', { token: auth.accessToken });
    let appId = myApps.data?.find((a) => a.status === 'UNDER_REVIEW')?.id;
    if (!appId) {
      const created = await request('/api/seller-applications', {
        method: 'POST',
        token: auth.accessToken,
        body: {
          shopName: shopInfo.name,
          businessLicense: 'GP-VN-2026',
          idCardNumber: '079099001234',
          taxCode: '0312345678',
          contactPhone: shopInfo.phone,
          address: shopInfo.address,
        },
      });
      appId = created.data?.id;
    }
    if (appId) {
      await request(`/api/seller-applications/${appId}/approve`, {
        method: 'POST',
        token: adminToken,
      });
    }
    auth = await ensureUser(email, password, fullName, shopInfo.phone);
  }

  let shopResp = await request('/api/shops/me', { token: auth.accessToken });
  if (shopResp.status === 404) {
    shopResp = await request('/api/shops', {
      method: 'POST',
      token: auth.accessToken,
      body: shopInfo,
    });
  }
  if (!shopResp.ok) {
    throw new Error(`Ensure shop failed: ${JSON.stringify(shopResp.data)}`);
  }
  return { auth, shop: shopResp.data };
}

async function ensureCategory(adminToken, existing, name, slug) {
  const found = existing.find((c) => c.slug === slug);
  if (found) {
    return found;
  }
  const res = await request('/api/categories', {
    method: 'POST',
    token: adminToken,
    body: { name, slug, parentId: null, status: 'ACTIVE' },
  });
  if (!res.ok) {
    throw new Error(`Create category ${slug} failed: ${JSON.stringify(res.data)}`);
  }
  return res.data;
}

async function ensureProduct(token, shopId, existingProducts, spec) {
  const found = existingProducts.find((p) => p.name === spec.name);
  if (found) {
    return found;
  }
  const imageUrl = await uploadPng(
    token,
    `${spec.slug}.png`,
    makeProductPng(spec.bg1, spec.bg2, spec.accent),
  );
  const res = await request(`/api/shops/${shopId}/products`, {
    method: 'POST',
    token,
    body: {
      name: spec.name,
      description: spec.description,
      status: 'ACTIVE',
      categoryIds: spec.categoryIds,
      imageUrls: [imageUrl],
      skus: spec.skus,
    },
  });
  if (!res.ok) {
    throw new Error(`Create product ${spec.name} failed: ${JSON.stringify(res.data)}`);
  }
  return res.data;
}

async function main() {
  console.log('Seeding EeasyShopping via API Gateway:', BASE_URL);
  const adminAuth = await ensureUser('admin@eeasyshopping.local', 'Admin@123456', 'Quản Trị Viên');
  const adminToken = adminAuth.accessToken;

  const existingCats = (await request('/api/public/categories')).data || [];
  const catTech = await ensureCategory(adminToken, existingCats, 'Công nghệ & Phụ kiện', 'cong-nghe-phu-kien');
  const catFashion = await ensureCategory(adminToken, existingCats, 'Thời trang tối giản', 'thoi-trang-toi-gian');
  const catHome = await ensureCategory(adminToken, existingCats, 'Nhà cửa & Đời sống', 'nha-cua-doi-song');
  const catDrink = await ensureCategory(adminToken, existingCats, 'Đồ uống & Sức khỏe', 'do-uong-suc-khoe');

  const studio = await ensureSeller(
    adminToken,
    'seller@eeasyshopping.local',
    'Seller@123456',
    'Minh Anh Studio',
    {
      name: 'An Nhiên Studio',
      description: 'Thời trang linen & đồ thủ công tinh giản sản xuất tại Việt Nam.',
      address: '42 Thảo Điền, TP. Thủ Đức, TP. Hồ Chí Minh',
      phone: '0909111222',
    },
  );

  const techShop = await ensureSeller(
    adminToken,
    'techseller@eeasyshopping.local',
    'Seller@123456',
    'Hoàng Long Tech',
    {
      name: 'Kỹ Nghệ Tech VN',
      description: 'Phụ kiện công nghệ, bàn phím cơ và thiết bị bàn làm việc tối giản.',
      address: '128 Nguyễn Thị Minh Khai, Quận 3, TP. Hồ Chí Minh',
      phone: '0909333444',
    },
  );

  const studioProdsExisting = (await request(`/api/shops/${studio.shop.id}/products?size=100`, { token: studio.auth.accessToken })).data?.content || [];
  const techProdsExisting = (await request(`/api/shops/${techShop.shop.id}/products?size=100`, { token: techShop.auth.accessToken })).data?.content || [];

  const studioSpecs = [
    {
      slug: 'ao-linen-co-tru',
      name: 'Áo Sơ Mi Linen Cổ Trụ Thoáng Mát',
      description: 'Chất liệu linen tưng tự nhiên dệt tại Bảo Lộc, thấm hút tốt, phù hợp khí hậu nhiệt đới.',
      categoryIds: [catFashion.id],
      svgTitle: 'Áo Linen Cổ Trụ',
      svgSub: 'An Nhiên Studio · Linen tự nhiên',
      bg1: '#ECFDF5',
      bg2: '#D1FAE5',
      accent: '#059669',
      skus: [
        { skuCode: 'LINEN-TRANG-M', variantDescription: 'Trắng Ngà / Size M', price: 390000, initialStock: 25, status: 'ACTIVE' },
        { skuCode: 'LINEN-REU-L', variantDescription: 'Xanh Rêu / Size L', price: 410000, initialStock: 18, status: 'ACTIVE' },
      ],
    },
    {
      slug: 'tui-tote-canvas',
      name: 'Túi Tote Canvas Đựng Laptop 14 Inch',
      description: 'Vải canvas 16oz dày dặn, có ngăn chống sốc laptop và túi phụ đựng bình nước.',
      categoryIds: [catFashion.id],
      svgTitle: 'Túi Tote Canvas 16oz',
      svgSub: 'Ngăn chống sốc 14 inch',
      bg1: '#FFF7ED',
      bg2: '#FFEDD5',
      accent: '#EA580C',
      skus: [
        { skuCode: 'TOTE-BE-14', variantDescription: 'Màu Be Tự Nhiên', price: 245000, initialStock: 40, status: 'ACTIVE' },
        { skuCode: 'TOTE-NAU-14', variantDescription: 'Nâu Đất', price: 245000, initialStock: 30, status: 'ACTIVE' },
      ],
    },
    {
      slug: 'binh-gom-bat-trang',
      name: 'Bộ Ấm Trà Gốm Men Rạn Bát Tràng',
      description: 'Chế tác thủ công bởi nghệ nhân Bát Tràng, giữ nhiệt tốt, hộp quà sang trọng.',
      categoryIds: [catHome.id],
      svgTitle: 'Ấm Trà Men Rạn',
      svgSub: 'Thủ công Bát Tràng · 6 chén',
      bg1: '#F0FDF4',
      bg2: '#DCFCE7',
      accent: '#047857',
      skus: [
        { skuCode: 'GOM-AM-6', variantDescription: 'Bộ 1 ấm 6 chén', price: 680000, initialStock: 12, status: 'ACTIVE' },
      ],
    },
    {
      slug: 'tra-o-long-cau-dat',
      name: 'Trà Ô Long Cầu Đất Thượng Hạng 250g',
      description: 'Thu hái từ đồi trà 1.600m tại Cầu Đất, Đà Lạt. Hương hoa tự nhiên, hậu ngọt sâu.',
      categoryIds: [catDrink.id],
      svgTitle: 'Trà Ô Long Cầu Đất',
      svgSub: 'Hộp thiếc 250g · Đà Lạt',
      bg1: '#ECFDF5',
      bg2: '#A7F3D0',
      accent: '#065F46',
      skus: [
        { skuCode: 'TRA-OL-250', variantDescription: 'Hộp 250g', price: 220000, initialStock: 35, status: 'ACTIVE' },
        { skuCode: 'TRA-OL-500', variantDescription: 'Hộp đôi 500g', price: 410000, initialStock: 20, status: 'ACTIVE' },
      ],
    },
  ];

  const techSpecs = [
    {
      slug: 'ban-phim-co-75',
      name: 'Bàn Phím Cơ Không Dây Layout 75% Gasket',
      description: 'Hỗ trợ 3 chế độ kết nối Bluetooth 5.3 / 2.4GHz / Type-C, hotswap 5 pin, pin 4000mAh.',
      categoryIds: [catTech.id],
      svgTitle: 'Bàn Phím Cơ 75%',
      svgSub: 'Tri-Mode · Gasket Mount',
      bg1: '#EFF6FF',
      bg2: '#DBEAFE',
      accent: '#059669',
      skus: [
        { skuCode: 'KB75-LINEAR', variantDescription: 'Xám Trắng / Linear Switch', price: 1490000, initialStock: 15, status: 'ACTIVE' },
        { skuCode: 'KB75-TACTILE', variantDescription: 'Xanh Rừng / Tactile Switch', price: 1550000, initialStock: 10, status: 'ACTIVE' },
      ],
    },
    {
      slug: 'chuot-cong-thai-hoc',
      name: 'Chuột Không Dây Công Thái Học Siêu Nhẹ 54g',
      description: 'Cảm biến PAW3395 chính xác cao, pin dùng đến 70 giờ, phù hợp làm việc lẫn chơi game.',
      categoryIds: [catTech.id],
      svgTitle: 'Chuột Siêu Nhẹ 54g',
      svgSub: 'PAW3395 · 2.4GHz + BT',
      bg1: '#F8FAFC',
      bg2: '#E2E8F0',
      accent: '#EA580C',
      skus: [
        { skuCode: 'MOUSE-DEN', variantDescription: 'Đen Nhám', price: 890000, initialStock: 22, status: 'ACTIVE' },
        { skuCode: 'MOUSE-TRANG', variantDescription: 'Trắng Sứ', price: 890000, initialStock: 19, status: 'ACTIVE' },
      ],
    },
    {
      slug: 'den-treo-man-hinh',
      name: 'Đèn Treo Màn Hình Chống Chói CRI 95+',
      description: 'Chiếu sáng bất đối xứng bảo vệ mắt, nút xoay không dây chỉnh độ sáng và nhiệt màu.',
      categoryIds: [catTech.id, catHome.id],
      svgTitle: 'Đèn Màn Hình CRI 95+',
      svgSub: 'Không chói · Điều khiển xoay',
      bg1: '#FFFBEB',
      bg2: '#FEF3C7',
      accent: '#D97706',
      skus: [
        { skuCode: 'LIGHTBAR-PRO', variantDescription: 'Bản Pro + Núm xoay', price: 750000, initialStock: 16, status: 'ACTIVE' },
      ],
    },
    {
      slug: 'ca-phe-specialty-arabica',
      name: 'Cà Phê Hạt Specialty Arabica Lâm Đồng',
      description: 'Rang vừa (Medium Roast), nốt hương socola đen, caramel và cam vàng dịu nhẹ.',
      categoryIds: [catDrink.id],
      svgTitle: 'Arabica Lâm Đồng',
      svgSub: 'Rang mới mỗi tuần · 500g',
      bg1: '#FEF2F2',
      bg2: '#FEE2E2',
      accent: '#B45309',
      skus: [
        { skuCode: 'COFFEE-HAT-500', variantDescription: 'Nguyên hạt 500g', price: 295000, initialStock: 30, status: 'ACTIVE' },
        { skuCode: 'COFFEE-XAY-500', variantDescription: 'Xay pha máy 500g', price: 295000, initialStock: 25, status: 'ACTIVE' },
      ],
    },
  ];

  const createdStudioProds = [];
  for (const spec of studioSpecs) {
    createdStudioProds.push(await ensureProduct(studio.auth.accessToken, studio.shop.id, studioProdsExisting, spec));
  }
  const createdTechProds = [];
  for (const spec of techSpecs) {
    createdTechProds.push(await ensureProduct(techShop.auth.accessToken, techShop.shop.id, techProdsExisting, spec));
  }

  // Ensure ShopCollections
  const studioCols = (await request(`/api/shops/${studio.shop.id}/collections`, { token: studio.auth.accessToken })).data || [];
  if (studioCols.length === 0 && createdStudioProds.length >= 2) {
    const col = await request(`/api/shops/${studio.shop.id}/collections`, {
      method: 'POST',
      token: studio.auth.accessToken,
      body: { name: 'Bộ Sưu Tập Mùa Hè', description: 'Sản phẩm linen & gốm tinh chọn', status: 'ACTIVE' },
    });
    if (col.ok) {
      for (let i = 0; i < 2; i++) {
        await request(`/api/collections/${col.data.id}/products`, {
          method: 'POST',
          token: studio.auth.accessToken,
          body: { productId: createdStudioProds[i].id, sortOrder: i },
        });
      }
    }
  }

  // Ensure demo Customer + default Address + 1 item in Cart
  const custAuth = await ensureUser('customer@eeasyshopping.local', 'Customer@123456', 'Nguyễn Bảo Châu', '0908889999');
  const addrs = (await request('/api/addresses', { token: custAuth.accessToken })).data || [];
  if (addrs.length === 0) {
    await request('/api/addresses', {
      method: 'POST',
      token: custAuth.accessToken,
      body: {
        recipientName: 'Nguyễn Bảo Châu',
        phone: '0908889999',
        street: '15 Lê Lợi',
        ward: 'Bến Nghé',
        district: 'Quận 1',
        city: 'TP. Hồ Chí Minh',
        isDefault: true,
      },
    });
  }
  const cart = (await request('/api/cart', { token: custAuth.accessToken })).data;
  if (cart && cart.items?.length === 0 && createdStudioProds[0]?.skus?.[0]?.id) {
    await request('/api/cart/items', {
      method: 'POST',
      token: custAuth.accessToken,
      body: { skuId: createdStudioProds[0].skus[0].id, quantity: 1 },
    });
  }

  console.log('Seed completed successfully! Products created:', createdStudioProds.length + createdTechProds.length);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
