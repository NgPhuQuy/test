import pytest

from support.config import SERVICE_AUTH_TOKEN
from support.helpers import assert_api_error, create_shop_and_product
from support.models import Role
from support.unique_data import random_uuid


def _place_sample_order(auth_client_factory, *, correlation_id: str | None = None):
    """Tạo đơn hàng mẫu để sinh notification và audit log cho Customer."""
    catalog = create_shop_and_product(auth_client_factory)
    sku_id = catalog["skus"][0]["id"]
    cust_client, cust = auth_client_factory(Role.CUSTOMER)

    cart = cust_client.post("/api/cart/items", json={"skuId": sku_id, "quantity": 1}).json()
    cart_item_id = cart["items"][0]["itemId"]

    addr = cust_client.post(
        "/api/addresses",
        json={
            "recipientName": "Noti Audit Tester",
            "phone": "0906667788",
            "street": "88 Cach Mang Thang 8",
            "district": "District 3",
            "city": "Ho Chi Minh",
            "isDefault": True,
        },
    ).json()

    headers = {"Idempotency-Key": f"noti-{random_uuid()}"}
    if correlation_id is not None:
        headers["X-Correlation-Id"] = correlation_id

    order_resp = cust_client.post(
        "/api/orders/checkout",
        headers=headers,
        json={
            "cartItemIds": [cart_item_id],
            "addressId": addr["id"],
            "paymentMethod": "VNPAY",
        },
    )
    assert order_resp.status_code == 201, order_resp.text
    return cust_client, cust, order_resp


@pytest.mark.p1
def test_noti_list_01_and_mark_read(auth_client_factory) -> None:
    """NOTI-LIST-01 — Customer xem danh sách thông báo sau khi đặt hàng và đánh dấu đã đọc."""
    cust_client, cust, _ = _place_sample_order(auth_client_factory)

    list_resp = cust_client.get("/api/notifications")
    assert list_resp.status_code == 200, list_resp.text
    notifications = list_resp.json()
    assert len(notifications) >= 1
    first = notifications[0]
    assert first["userId"] == cust.user_id

    read_resp = cust_client.patch(f"/api/notifications/{first['id']}/read")
    assert read_resp.status_code == 200, read_resp.text
    read_body = read_resp.json()
    assert read_body["id"] == first["id"]
    assert read_body["isRead"] is True
    assert read_body["readAt"] is not None


@pytest.mark.p2
def test_noti_dev_01_register_and_delete_device_token(auth_client_factory) -> None:
    """NOTI-DEV-01 — Đăng ký và xóa device token (201/204)."""
    cust_client, cust = auth_client_factory(Role.CUSTOMER)
    token_value = f"fcm-token-{random_uuid()}"

    reg_resp = cust_client.post(
        "/api/notifications/device-tokens",
        json={"token": token_value, "platform": "ANDROID"},
    )
    assert reg_resp.status_code == 201, reg_resp.text
    body = reg_resp.json()
    assert body["id"]
    assert body["userId"] == cust.user_id
    assert body["token"] == token_value
    assert body["platform"] == "ANDROID"

    del_resp = cust_client.delete(f"/api/notifications/device-tokens/{body['id']}")
    assert del_resp.status_code == 204, del_resp.text


@pytest.mark.p1
def test_audit_log_01_correlation_id_propagation(auth_client_factory) -> None:
    """AUDIT-LOG-01 — X-Correlation-Id được truyền qua Gateway -> Order -> Audit Service và Admin tra cứu được."""
    corr_id = f"corr-{random_uuid()}"
    _, cust, order_resp = _place_sample_order(auth_client_factory, correlation_id=corr_id)
    assert order_resp.headers.get("X-Correlation-Id") == corr_id
    order_id = order_resp.json()["id"]

    admin_client, _ = auth_client_factory(Role.ADMIN)
    logs_resp = admin_client.get(
        "/api/audit/logs",
        params={"correlationId": corr_id},
    )
    assert logs_resp.status_code == 200, logs_resp.text
    page = logs_resp.json()
    entries = page["content"]
    assert len(entries) >= 1, f"Expected audit logs for correlationId={corr_id}, got: {page}"
    assert any(
        entry["correlationId"] == corr_id
        and entry["targetId"] == order_id
        and entry["actorId"] == cust.user_id
        for entry in entries
    )


@pytest.mark.p1
def test_audit_sec_01_customer_forbidden_and_forged_service_token_stripped(
    auth_client_factory,
) -> None:
    """AUDIT-SEC-01 — Customer bị 403 trên GET /api/audit/logs và POST /api/audit/events kể cả khi giả mạo X-Service-Token."""
    cust_client, cust = auth_client_factory(Role.CUSTOMER)

    logs_resp = cust_client.get("/api/audit/logs")
    assert_api_error(logs_resp, 403, "FORBIDDEN")

    forged_resp = cust_client.post(
        "/api/audit/events",
        headers={"X-Service-Token": SERVICE_AUTH_TOKEN},
        json={
            "eventType": "ForgedEvent",
            "actorId": cust.user_id,
            "actorRole": "CUSTOMER",
            "action": "FORGE",
            "targetType": "AUDIT",
            "targetId": "fake-1",
            "result": "SUCCESS",
            "sourceService": "attacker",
        },
    )
    assert_api_error(forged_resp, 403, "FORBIDDEN")
