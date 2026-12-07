export interface ApiErrorBody {
  status: number;
  error: string;
  message: string;
  timestamp: string;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface UserSummary {
  id: string;
  email: string;
  fullName: string;
  phone?: string | null;
  emailVerified: boolean;
  status: string;
  roles: string[];
  permissions: string[];
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserSummary;
}

export interface RegisterResponse {
  userId: string;
  email: string;
  fullName: string;
  emailVerified: boolean;
  verificationToken?: string | null;
}

export interface Address {
  id: string;
  userId: string;
  recipientName: string;
  phone: string;
  street: string;
  ward?: string | null;
  district: string;
  city: string;
  isDefault: boolean;
  fullAddress: string;
  createdAt: string;
  updatedAt: string;
}

export interface Category {
  id: string;
  name: string;
  slug: string;
  parentId?: string | null;
  status: string;
}

export interface ProductImage {
  id: string;
  url: string;
  sortOrder: number;
}

export interface Sku {
  id: string;
  productId: string;
  skuCode: string;
  variantDescription: string;
  price: number;
  status: string;
  stockQuantity: number;
  reservedQuantity: number;
  availableStock: number;
}

export interface Product {
  id: string;
  shopId: string;
  shopName: string;
  name: string;
  description?: string | null;
  status: string;
  categoryIds: string[];
  images: ProductImage[];
  skus: Sku[];
  createdAt: string;
  updatedAt: string;
}

export interface Shop {
  id: string;
  ownerId: string;
  name: string;
  description?: string | null;
  address: string;
  phone?: string | null;
  logoUrl?: string | null;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface CollectionItem {
  productId: string;
  productName: string;
  sortOrder: number;
}

export interface ShopCollection {
  id: string;
  shopId: string;
  name: string;
  description?: string | null;
  status: string;
  items: CollectionItem[];
}

export interface SellerApplication {
  id: string;
  userId: string;
  shopName: string;
  businessLicense?: string | null;
  idCardNumber: string;
  taxCode?: string | null;
  contactPhone: string;
  address: string;
  status: string;
  rejectionReason?: string | null;
  reviewedBy?: string | null;
  reviewedAt?: string | null;
  createdAt: string;
}

export type AvailabilityStatus = 'AVAILABLE' | 'UNAVAILABLE' | 'UNKNOWN';

export interface CartItem {
  itemId: string;
  skuId: string;
  quantity: number;
  version: number;
  availabilityStatus: AvailabilityStatus;
  priceUnavailable: boolean;
  estimatedUnitPrice: number | null;
}

export interface Cart {
  cartId: string | null;
  items: CartItem[];
}

export interface OrderItem {
  id: string;
  skuId: string;
  skuCode: string;
  productName: string;
  variantDescription?: string | null;
  unitPrice: number;
  quantity: number;
  lineTotal: number;
  discountAmount: number;
}

export interface ShopOrder {
  id: string;
  orderId: string;
  shopId: string;
  shopName: string;
  status: string;
  subtotalAmount: number;
  shippingRecipientName?: string | null;
  shippingRecipientPhone?: string | null;
  shippingAddressText?: string | null;
  createdAt: string;
  updatedAt: string;
  items: OrderItem[];
}

export interface Order {
  id: string;
  userId: string;
  status: string;
  totalAmount: number;
  shippingFee: number;
  discountAmount: number;
  shippingRecipientName: string;
  shippingRecipientPhone: string;
  shippingAddressText: string;
  reservationKey: string;
  paymentId?: string | null;
  paymentUrl?: string | null;
  createdAt: string;
  updatedAt: string;
  shopOrders: ShopOrder[];
}

export interface PaymentRecord {
  id: string;
  orderId: string;
  userId: string;
  amount: number;
  currency: string;
  providerCode: string;
  status: string;
  providerRef?: string | null;
  paymentUrl?: string | null;
  createdAt: string;
}

export interface NotificationItem {
  id: string;
  userId: string;
  eventType: string;
  title: string;
  content: string;
  isRead: boolean;
  readAt?: string | null;
  createdAt: string;
}

export interface AuditLog {
  id: string;
  eventType: string;
  actorId?: string | null;
  actorRole?: string | null;
  action: string;
  targetType: string;
  targetId?: string | null;
  result: string;
  correlationId?: string | null;
  sourceService: string;
  metadataJson?: string | null;
  occurredAt: string;
}

export interface RoleRecord {
  id: string;
  name: string;
  description?: string | null;
  permissions: { id: string; code: string; description?: string | null }[];
}
