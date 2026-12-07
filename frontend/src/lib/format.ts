export function formatVnd(amount: number | null | undefined): string {
  if (amount === null || amount === undefined || Number.isNaN(amount)) {
    return 'Chưa có giá';
  }
  return new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency: 'VND',
    maximumFractionDigits: 0,
  }).format(amount);
}

export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) {
    return '—';
  }
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return iso;
  }
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(date);
}

export const ORDER_STATUS_LABELS: Record<string, { label: string; tone: 'emerald' | 'amber' | 'orange' | 'red' | 'slate' }> = {
  PENDING_PAYMENT: { label: 'Chờ thanh toán', tone: 'amber' },
  PAID: { label: 'Đã thanh toán', tone: 'emerald' },
  PROCESSING: { label: 'Đang xử lý', tone: 'amber' },
  COMPLETED: { label: 'Hoàn tất', tone: 'emerald' },
  CANCELLED: { label: 'Đã hủy', tone: 'slate' },
  PAYMENT_FAILED: { label: 'Thanh toán lỗi', tone: 'red' },
  CONFIRMED: { label: 'Đã xác nhận', tone: 'emerald' },
  PACKING: { label: 'Đang đóng gói', tone: 'amber' },
  SHIPPED: { label: 'Đang giao hàng', tone: 'orange' },
  DELIVERED: { label: 'Đã giao hàng', tone: 'emerald' },
  UNDER_REVIEW: { label: 'Chờ duyệt', tone: 'amber' },
  APPROVED: { label: 'Đã duyệt', tone: 'emerald' },
  REJECTED: { label: 'Từ chối', tone: 'red' },
  ACTIVE: { label: 'Hoạt động', tone: 'emerald' },
  SUSPENDED: { label: 'Tạm khóa', tone: 'red' },
  INACTIVE: { label: 'Ngừng bán', tone: 'slate' },
  AVAILABLE: { label: 'Sẵn sàng', tone: 'emerald' },
  UNAVAILABLE: { label: 'Ngừng bán', tone: 'red' },
  UNKNOWN: { label: 'Chưa xác minh', tone: 'amber' },
  PENDING: { label: 'Đang chờ', tone: 'amber' },
  SUCCEEDED: { label: 'Thành công', tone: 'emerald' },
  FAILED: { label: 'Thất bại', tone: 'red' },
};
