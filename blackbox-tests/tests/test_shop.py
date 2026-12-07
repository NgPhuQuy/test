import httpx
import pytest

from support.config import DEFAULT_USER_PASSWORD
from support.helpers import assert_api_error
from support.models import Role
from support.unique_data import random_email, random_sku_code, random_slug
from support.user_factory import login_user, register_and_verify_customer

# Minimal valid 1x1 transparent PNG bytes
_TINY_PNG = (
    b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01"
    b"\x08\x06\x00\x00\x00\x1f\x15c4\x00\x00\x00\nIDATx\x9cc\x00\x01\x00"
    b"\x00\x05\x00\x01\r\n-\xb4\x00\x00\x00\x00IEND\xaeB`\x82"
)


@pytest.mark.p1
def test_shop_app_01_unverified_blocked(api_client: httpx.Client) -> None:
    """SHOP-APP-01 — Tài khoản chưa xác thực email bị chặn (403) khi nộp hồ sơ Seller."""
    email = random_email("unverified")
    reg = api_client.post(
        "/api/public/auth/register",
        json={
            "email": email,
            "password": DEFAULT_USER_PASSWORD,
            "fullName": "Unverified User",
        },
    )
    assert reg.status_code == 201, reg.text
    auth = login_user(api_client, email, DEFAULT_USER_PASSWORD)

    resp = api_client.post(
        "/api/seller-applications",
        headers={"Authorization": f"Bearer {auth['accessToken']}"},
        json={
            "shopName": f"Unverified Shop {random_slug('s')}",
            "businessLicense": "BL-001",
            "idCardNumber": "079099000001",
            "taxCode": "0312345679",
            "contactPhone": "0901111222",
            "address": "1 Le Duan, District 1, HCMC",
        },
    )
    assert_api_error(resp, 403, "FORBIDDEN")


@pytest.mark.p1
def test_shop_app_02_approve_and_relogin_as_seller(
    api_client: httpx.Client,
    auth_client_factory,
) -> None:
    """SHOP-APP-02 — Customer đã xác thực nộp hồ sơ -> Admin duyệt -> Re-login có role SELLER."""
    email, password, user_id = register_and_verify_customer(api_client, full_name="Aspiring Seller")
    cust_auth = login_user(api_client, email, password)
    cust_headers = {"Authorization": f"Bearer {cust_auth['accessToken']}"}

    submit = api_client.post(
        "/api/seller-applications",
        headers=cust_headers,
        json={
            "shopName": f"Approved Shop {random_slug('app')}",
            "businessLicense": "BL-2026-888",
            "idCardNumber": "079099009999",
            "taxCode": "0312345999",
            "contactPhone": "0903334444",
            "address": "88 Hai Ba Trung, District 1, HCMC",
        },
    )
    assert submit.status_code == 201, submit.text
    app_data = submit.json()
    assert app_data["status"] == "UNDER_REVIEW"
    assert app_data["userId"] == user_id

    admin_client, _ = auth_client_factory(Role.ADMIN)
    approve = admin_client.post(f"/api/seller-applications/{app_data['id']}/approve")
    assert approve.status_code == 200, approve.text
    assert approve.json()["status"] == "APPROVED"

    seller_auth = login_user(api_client, email, password)
    assert "SELLER" in seller_auth["user"]["roles"]
    assert "SHOP_CREATE" in seller_auth["user"]["permissions"]


@pytest.mark.p1
def test_shop_create_01_and_get_me(auth_client_factory) -> None:
    """SHOP-CREATE-01 — Seller tạo Shop mới (201) và đọc lại qua /api/shops/me (200)."""
    seller_client, seller = auth_client_factory(Role.SELLER)
    shop_name = f"Eeasy Flagship {random_slug('shop')}"

    create_resp = seller_client.post(
        "/api/shops",
        json={
            "name": shop_name,
            "description": "Cửa hàng chính hãng",
            "address": "100 Nguyen Thi Minh Khai, HCMC",
            "phone": "0905556666",
        },
    )
    assert create_resp.status_code == 201, create_resp.text
    shop = create_resp.json()
    assert shop["id"]
    assert shop["ownerId"] == seller.user_id
    assert shop["name"] == shop_name
    assert shop["status"] == "ACTIVE"

    me_resp = seller_client.get("/api/shops/me")
    assert me_resp.status_code == 200, me_resp.text
    assert me_resp.json()["id"] == shop["id"]


@pytest.mark.p1
def test_shop_cat_01_admin_creates_category(api_client: httpx.Client, auth_client_factory) -> None:
    """SHOP-CAT-01 — Admin tạo danh mục (201) và public catalog trả về danh mục đó (200)."""
    admin_client, _ = auth_client_factory(Role.ADMIN)
    slug = random_slug("cat")
    cat_name = f"Electronics {slug}"

    resp = admin_client.post(
        "/api/categories",
        json={
            "name": cat_name,
            "slug": slug,
            "status": "ACTIVE",
        },
    )
    assert resp.status_code == 201, resp.text
    cat = resp.json()
    assert cat["id"]
    assert cat["slug"] == slug
    assert cat["status"] == "ACTIVE"

    pub_resp = api_client.get("/api/public/categories")
    assert pub_resp.status_code == 200, pub_resp.text
    assert any(c["id"] == cat["id"] for c in pub_resp.json())


@pytest.mark.p1
def test_shop_prod_01_product_sku_inventory_collection_public(
    api_client: httpx.Client,
    auth_client_factory,
) -> None:
    """SHOP-PROD-01 — Seller tạo Product + SKU + cập nhật Inventory + Collection và tra cứu Public Catalog."""
    admin_client, _ = auth_client_factory(Role.ADMIN)
    cat_slug = random_slug("cat")
    cat_resp = admin_client.post(
        "/api/categories",
        json={"name": f"Cat {cat_slug}", "slug": cat_slug, "status": "ACTIVE"},
    )
    assert cat_resp.status_code == 201, cat_resp.text
    category_id = cat_resp.json()["id"]

    seller_client, _ = auth_client_factory(Role.SELLER)
    shop_resp = seller_client.post(
        "/api/shops",
        json={
            "name": f"Catalog Shop {random_slug('s')}",
            "description": "Shop bán đồ công nghệ",
            "address": "50 Pasteur, District 1, HCMC",
            "phone": "0907778888",
        },
    )
    assert shop_resp.status_code == 201, shop_resp.text
    shop_id = shop_resp.json()["id"]

    unique_keyword = random_slug("kw")
    prod_name = f"Wireless Mouse {unique_keyword}"
    prod_resp = seller_client.post(
        f"/api/shops/{shop_id}/products",
        json={
            "name": prod_name,
            "description": "Chuột không dây pin sạc",
            "status": "ACTIVE",
            "categoryIds": [category_id],
            "imageUrls": ["https://example.test/mouse.png"],
        },
    )
    assert prod_resp.status_code == 201, prod_resp.text
    product = prod_resp.json()
    product_id = product["id"]
    assert category_id in product["categoryIds"]

    sku_code = random_sku_code("MOUSE")
    sku_resp = seller_client.post(
        f"/api/products/{product_id}/skus",
        json={
            "skuCode": sku_code,
            "variantDescription": "Matte Black",
            "price": "250000.00",
            "initialStock": 5,
            "status": "ACTIVE",
        },
    )
    assert sku_resp.status_code == 201, sku_resp.text
    sku = sku_resp.json()
    sku_id = sku["id"]
    assert sku["availableStock"] == 5

    inv_resp = seller_client.put(
        f"/api/skus/{sku_id}/inventory",
        json={"stockQuantity": 25},
    )
    assert inv_resp.status_code == 200, inv_resp.text
    assert inv_resp.json()["stockQuantity"] == 25
    assert inv_resp.json()["availableStock"] == 25

    coll_resp = seller_client.post(
        f"/api/shops/{shop_id}/collections",
        json={"name": f"Best Sellers {unique_keyword}", "description": "Top picks", "status": "ACTIVE"},
    )
    assert coll_resp.status_code == 201, coll_resp.text
    collection_id = coll_resp.json()["id"]

    add_coll = seller_client.post(
        f"/api/collections/{collection_id}/products",
        json={"productId": product_id, "sortOrder": 1},
    )
    assert add_coll.status_code == 200, add_coll.text
    assert any(item["productId"] == product_id for item in add_coll.json()["items"])

    search_resp = api_client.get(
        "/api/public/products",
        params={"q": unique_keyword, "categoryId": category_id, "shopId": shop_id},
    )
    assert search_resp.status_code == 200, search_resp.text
    search_page = search_resp.json()
    assert any(p["id"] == product_id for p in search_page["content"])

    prod_detail = api_client.get(f"/api/public/products/{product_id}")
    assert prod_detail.status_code == 200, prod_detail.text
    detail = prod_detail.json()
    assert detail["id"] == product_id
    assert len(detail["skus"]) == 1
    assert detail["skus"][0]["availableStock"] == 25

    shop_detail = api_client.get(f"/api/public/shops/{shop_id}")
    assert shop_detail.status_code == 200, shop_detail.text
    assert shop_detail.json()["id"] == shop_id

    pub_colls = api_client.get(f"/api/public/shops/{shop_id}/collections")
    assert pub_colls.status_code == 200, pub_colls.text
    assert any(
        c["id"] == collection_id and any(i["productId"] == product_id for i in c["items"])
        for c in pub_colls.json()
    )


@pytest.mark.p2
def test_shop_media_01_upload_minio(auth_client_factory) -> None:
    """SHOP-MEDIA-01 — Upload ảnh PNG qua /api/media/upload vào MinIO trả về 201 và URL."""
    seller_client, _ = auth_client_factory(Role.SELLER)
    resp = seller_client.post(
        "/api/media/upload",
        files={"file": ("pixel.png", _TINY_PNG, "image/png")},
    )
    assert resp.status_code == 201, resp.text
    body = resp.json()
    assert body["id"]
    assert body["url"].startswith("http")
    assert body["contentType"] == "image/png"
    assert body["sizeBytes"] == len(_TINY_PNG)
