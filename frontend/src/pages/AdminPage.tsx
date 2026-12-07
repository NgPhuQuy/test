import { useEffect, useState, type FormEvent } from 'react';
import { ShieldCheck, Tags, Activity, Key, Check, X, Trash2 } from 'lucide-react';
import { apiRequest } from '../lib/api';
import { formatDateTime } from '../lib/format';
import type { AuditLog, Category, PageResponse, RoleRecord, SellerApplication } from '../lib/types';
import { useToast } from '../context/ToastContext';
import { StatusBadge } from '../components/StatusBadge';

type AdminTab = 'applications' | 'categories' | 'audit' | 'roles';

export function AdminPage() {
  const { showToast } = useToast();
  const [tab, setTab] = useState<AdminTab>('applications');

  const [applications, setApplications] = useState<SellerApplication[]>([]);
  const [categories, setCategories] = useState<Category[]>([]);
  const [auditLogs, setAuditLogs] = useState<AuditLog[]>([]);
  const [roles, setRoles] = useState<RoleRecord[]>([]);

  const [catForm, setCatForm] = useState({ name: '', slug: '' });
  const [auditFilter, setAuditFilter] = useState({ eventType: '', sourceService: '' });

  const loadTab = async (target: AdminTab) => {
    try {
      if (target === 'applications') {
        const res = await apiRequest<PageResponse<SellerApplication>>('/api/seller-applications?size=50');
        setApplications(res.content ?? []);
      } else if (target === 'categories') {
        const res = await apiRequest<Category[]>('/api/public/categories', { auth: false });
        setCategories(res);
      } else if (target === 'audit') {
        const params = new URLSearchParams({ size: '30' });
        if (auditFilter.eventType.trim()) {
          params.set('eventType', auditFilter.eventType.trim());
        }
        if (auditFilter.sourceService.trim()) {
          params.set('sourceService', auditFilter.sourceService.trim());
        }
        const res = await apiRequest<PageResponse<AuditLog>>(`/api/audit/logs?${params.toString()}`);
        setAuditLogs(res.content ?? []);
      } else if (target === 'roles') {
        const res = await apiRequest<RoleRecord[]>('/api/roles');
        setRoles(res);
      }
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Không tải được dữ liệu quản trị.', 'error');
    }
  };

  useEffect(() => {
    void loadTab(tab);
  }, [tab]);

  const handleApprove = async (id: string) => {
    try {
      const updated = await apiRequest<SellerApplication>(`/api/seller-applications/${id}/approve`, {
        method: 'POST',
      });
      setApplications((prev) => prev.map((a) => (a.id === id ? updated : a)));
      showToast('Đã phê duyệt hồ sơ & cấp quyền SELLER.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Phê duyệt thất bại.', 'error');
    }
  };

  const handleReject = async (id: string) => {
    try {
      const updated = await apiRequest<SellerApplication>(`/api/seller-applications/${id}/reject`, {
        method: 'POST',
        body: { reason: 'Hồ sơ chưa đáp ứng đầy đủ thông tin.' },
      });
      setApplications((prev) => prev.map((a) => (a.id === id ? updated : a)));
      showToast('Đã từ chối hồ sơ.', 'info');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Từ chối thất bại.', 'error');
    }
  };

  const handleCreateCategory = async (e: FormEvent) => {
    e.preventDefault();
    try {
      const created = await apiRequest<Category>('/api/categories', {
        method: 'POST',
        body: { name: catForm.name, slug: catForm.slug, parentId: null, status: 'ACTIVE' },
      });
      setCategories((prev) => [...prev, created]);
      setCatForm({ name: '', slug: '' });
      showToast('Đã thêm danh mục mới.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Tạo danh mục thất bại.', 'error');
    }
  };

  const handleDeleteCategory = async (id: string) => {
    try {
      await apiRequest(`/api/categories/${id}`, { method: 'DELETE' });
      setCategories((prev) => prev.filter((c) => c.id !== id));
      showToast('Đã xóa danh mục.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Xóa danh mục thất bại.', 'error');
    }
  };

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 space-y-6">
      <div>
        <h1 className="font-display text-2xl font-extrabold text-slate-900">Bảng điều khiển Quản trị</h1>
        <p className="text-sm text-slate-600">Duyệt hồ sơ người bán, quản lý danh mục, phân quyền RBAC và kiểm toán hệ thống.</p>
      </div>

      <div className="flex flex-wrap gap-2 border-b border-slate-200 pb-3">
        {[
          { key: 'applications', label: 'Duyệt người bán', icon: ShieldCheck },
          { key: 'categories', label: 'Danh mục', icon: Tags },
          { key: 'audit', label: 'Nhật ký Audit', icon: Activity },
          { key: 'roles', label: 'Role & Permission', icon: Key },
        ].map((item) => {
          const Icon = item.icon;
          return (
            <button
              key={item.key}
              type="button"
              onClick={() => setTab(item.key as AdminTab)}
              className={`inline-flex items-center gap-2 rounded-xl px-4 py-2 text-sm font-semibold ${
                tab === item.key
                  ? 'bg-emerald-600 text-white'
                  : 'border border-slate-200 bg-white text-slate-700 hover:border-emerald-300'
              }`}
            >
              <Icon className="h-4 w-4" />
              {item.label}
            </button>
          );
        })}
      </div>

      {tab === 'applications' && (
        <div className="space-y-3">
          {applications.map((app) => (
            <div key={app.id} className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-slate-200 bg-white p-5">
              <div className="space-y-1 text-sm">
                <div className="flex items-center gap-2.5">
                  <span className="font-display font-bold text-slate-900">{app.shopName}</span>
                  <StatusBadge status={app.status} />
                </div>
                <p className="text-xs text-slate-500">
                  CCCD: {app.idCardNumber} · SĐT: {app.contactPhone} · Địa chỉ: {app.address}
                </p>
              </div>
              {app.status === 'UNDER_REVIEW' && (
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() => void handleApprove(app.id)}
                    className="inline-flex items-center gap-1 rounded-xl bg-emerald-600 px-3.5 py-2 text-xs font-bold text-white hover:bg-emerald-700"
                  >
                    <Check className="h-3.5 w-3.5" /> Phê duyệt
                  </button>
                  <button
                    type="button"
                    onClick={() => void handleReject(app.id)}
                    className="inline-flex items-center gap-1 rounded-xl border border-red-200 px-3.5 py-2 text-xs font-bold text-red-700 hover:bg-red-50"
                  >
                    <X className="h-3.5 w-3.5" /> Từ chối
                  </button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}

      {tab === 'categories' && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <form onSubmit={handleCreateCategory} className="lg:col-span-4 rounded-2xl border border-slate-200 bg-white p-5 space-y-3 self-start">
            <h2 className="font-display text-base font-bold text-slate-900">Thêm danh mục</h2>
            <input
              required
              placeholder="Tên danh mục"
              value={catForm.name}
              onChange={(e) => setCatForm((p) => ({ ...p, name: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
            />
            <input
              required
              placeholder="Slug (vd: do-gia-dung)"
              value={catForm.slug}
              onChange={(e) => setCatForm((p) => ({ ...p, slug: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
            />
            <button type="submit" className="w-full rounded-xl bg-emerald-600 py-2.5 text-sm font-bold text-white hover:bg-emerald-700">
              Tạo danh mục
            </button>
          </form>

          <div className="lg:col-span-8 grid grid-cols-1 gap-3 sm:grid-cols-2">
            {categories.map((cat) => (
              <div key={cat.id} className="flex items-center justify-between rounded-2xl border border-slate-200 bg-white p-4">
                <div>
                  <p className="font-display text-sm font-bold text-slate-900">{cat.name}</p>
                  <p className="font-mono text-xs text-slate-400">{cat.slug}</p>
                </div>
                <button
                  type="button"
                  onClick={() => void handleDeleteCategory(cat.id)}
                  aria-label="Xóa danh mục"
                  className="rounded-lg p-2 text-slate-400 hover:bg-red-50 hover:text-red-600"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'audit' && (
        <div className="space-y-4">
          <div className="flex flex-wrap gap-2">
            <input
              placeholder="Lọc eventType (vd: OrderPlaced)"
              value={auditFilter.eventType}
              onChange={(e) => setAuditFilter((p) => ({ ...p, eventType: e.target.value }))}
              className="rounded-xl border border-slate-200 bg-white px-3 py-2 text-sm"
            />
            <input
              placeholder="Lọc sourceService (vd: order-service)"
              value={auditFilter.sourceService}
              onChange={(e) => setAuditFilter((p) => ({ ...p, sourceService: e.target.value }))}
              className="rounded-xl border border-slate-200 bg-white px-3 py-2 text-sm"
            />
            <button
              type="button"
              onClick={() => void loadTab('audit')}
              className="rounded-xl bg-emerald-600 px-4 py-2 text-sm font-bold text-white hover:bg-emerald-700"
            >
              Lọc log
            </button>
          </div>

          <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-200 bg-slate-50 text-slate-600">
                <tr>
                  <th className="px-4 py-3 font-bold">Thời gian</th>
                  <th className="px-4 py-3 font-bold">Sự kiện</th>
                  <th className="px-4 py-3 font-bold">Service</th>
                  <th className="px-4 py-3 font-bold">Hành động</th>
                  <th className="px-4 py-3 font-bold">Kết quả</th>
                  <th className="px-4 py-3 font-bold">Correlation ID</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {auditLogs.map((log) => (
                  <tr key={log.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-2.5 whitespace-nowrap text-slate-500">{formatDateTime(log.occurredAt)}</td>
                    <td className="px-4 py-2.5 font-semibold text-slate-900">{log.eventType}</td>
                    <td className="px-4 py-2.5 font-mono text-emerald-800">{log.sourceService}</td>
                    <td className="px-4 py-2.5">{log.action} ({log.targetType})</td>
                    <td className="px-4 py-2.5">
                      <span className="rounded-full bg-emerald-50 px-2 py-0.5 font-semibold text-emerald-800">
                        {log.result}
                      </span>
                    </td>
                    <td className="px-4 py-2.5 font-mono text-slate-400">{log.correlationId?.slice(0, 12) ?? '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'roles' && (
        <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
          {roles.map((role) => (
            <div key={role.id} className="rounded-2xl border border-slate-200 bg-white p-5 space-y-3">
              <div>
                <h3 className="font-display text-base font-extrabold text-emerald-900">{role.name}</h3>
                <p className="text-xs text-slate-500">{role.description}</p>
              </div>
              <div className="flex flex-wrap gap-1.5">
                {role.permissions.map((perm) => (
                  <span
                    key={perm.id}
                    className="rounded-md bg-slate-100 px-2 py-0.5 font-mono text-[11px] text-slate-700"
                  >
                    {perm.code}
                  </span>
                ))}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
