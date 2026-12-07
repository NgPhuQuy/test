import httpx
import pytest

from support.helpers import (
    assert_api_error,
    build_vnpay_callback_params,
    create_shop_and_product,
)
from support.models import Role
from support.unique_data import random_sku_code, random_slug, random_uuid


@pytest.mark.p1
def test_order_e2e_01_checkout_vnpay_and_fulfillment(
    api_client: httpx.Client,
    auth_client_factory,
) -> None:
    """ORDER-E2E-01 — Checkout idempotent, snapshot bất biến, cart auto-cleanup, VNPay IPN/Return và Seller fulfillment."""
    sku_a_code = random_sku_code("ORD-A")
    sku_b_code = random_sku_code("ORD-B")
    catalog = create_shop_and_product(
        auth_client_factory,
        skus=[
            {
                "skuCode": sku_a_code,
                "variantDescription": "Size M",
                "price": "120000.00",
                "initialStock": 10,
                "status": "ACTIVE",
            },
            {
                "skuCode": sku_b_code,
                "variantDescription": "Size L",
                "price": "50000.00",
                "initialStock": 10,
                "status": "ACTIVE",
            },
        ],
    )
    seller_client = catalog["seller_client"]
    product = catalog["product"]
    original_product_name = product["name"]
    sku_a = next(s for s in catalog["skus"] if s["skuCode"] == sku_a_code)
    sku_b = next(s for s in catalog["skus"] if s["skuCode"] == sku_b_code)

    cust_client, _ = auth_client_factory(Role.CUSTOMER)

    # 1. Customer adds 2 items to cart (will buy SKU A, keep SKU B)
    cust_client.post("/api/cart/items", json={"skuId": sku_a["id"], "quantity": 2})
    cart_resp = cust_client.post("/api/cart/items", json={"skuId": sku_b["id"], "quantity": 1})
    assert cart_resp.status_code == 200, cart_resp.text
    cart_items = cart_resp.json()["items"]
    item_a = next(i for i in cart_items if i["skuId"] == sku_a["id"])
    item_b = next(i for i in cart_items if i["skuId"] == sku_b["id"])

    # 2. Customer creates shipping address
    original_recipient = f"Buyer {random_slug('rcp')}"
    addr_resp = cust_client.post(
        "/api/addresses",
        json={
            "recipientName": original_recipient,
            "phone": "0902223344",
            "street": "15 Dong Khoi",
            "ward": "Ben Nghe",
            "district": "District 1",
            "city": "Ho Chi Minh",
            "isDefault": True,
        },
    )
    assert addr_resp.status_code == 201, addr_resp.text
    address = addr_resp.json()

    # 3. Checkout with Idempotency-Key (only item A)
    idem_key = f"idem-{random_uuid()}"
    checkout_payload = {
        "cartItemIds": [item_a["itemId"]],
        "addressId": address["id"],
        "paymentMethod": "VNPAY",
    }
    checkout_1 = cust_client.post(
        "/api/orders/checkout",
        headers={"Idempotency-Key": idem_key},
        json=checkout_payload,
    )
    assert checkout_1.status_code == 201, checkout_1.text
    order = checkout_1.json()
    order_id = order["id"]
    assert order["status"] == "PENDING_PAYMENT"
    assert float(order["totalAmount"]) == 240000.0
    assert order["paymentId"]
    assert order["paymentUrl"]
    assert len(order["shopOrders"]) == 1
    shop_order = order["shopOrders"][0]
    shop_order_id = shop_order["id"]
    assert shop_order["status"] == "PENDING_PAYMENT"

    # 4. Idempotent replay returns 200 and same orderId
    checkout_2 = cust_client.post(
        "/api/orders/checkout",
        headers={"Idempotency-Key": idem_key},
        json=checkout_payload,
    )
    assert checkout_2.status_code == 200, checkout_2.text
    assert checkout_2.json()["id"] == order_id

    # 5. Snapshot immutability: mutate Address, Product name, and SKU price
    upd_addr = cust_client.patch(
        f"/api/addresses/{address['id']}",
        json={"recipientName": "Mutated Recipient", "street": "999 Mutated Street"},
    )
    assert upd_addr.status_code == 200, upd_addr.text

    upd_prod = seller_client.patch(
        f"/api/products/{product['id']}",
        json={"name": f"Mutated Product {random_slug('mut')}"},
    )
    assert upd_prod.status_code == 200, upd_prod.text

    upd_sku = seller_client.patch(
        f"/api/skus/{sku_a['id']}",
        json={"price": "999000.00"},
    )
    assert upd_sku.status_code == 200, upd_sku.text

    order_after_mutation = cust_client.get(f"/api/orders/{order_id}")
    assert order_after_mutation.status_code == 200, order_after_mutation.text
    snap = order_after_mutation.json()
    assert snap["shippingRecipientName"] == original_recipient
    assert "15 Dong Khoi" in snap["shippingAddressText"]
    snap_item = snap["shopOrders"][0]["items"][0]
    assert snap_item["productName"] == original_product_name
    assert float(snap_item["unitPrice"]) == 120000.0

    # 6. Cart auto-cleanup removed ONLY purchased item A, item B remains
    cart_after = cust_client.get("/api/cart")
    assert cart_after.status_code == 200, cart_after.text
    remaining_ids = [i["itemId"] for i in cart_after.json()["items"]]
    assert item_a["itemId"] not in remaining_ids
    assert item_b["itemId"] in remaining_ids

    # 7. Payment lookup and VNPay signature validation
    pay_resp = cust_client.get(f"/api/payments/by-order/{order_id}")
    assert pay_resp.status_code == 200, pay_resp.text
    assert pay_resp.json()["status"] == "PENDING"

    valid_params = build_vnpay_callback_params(order["paymentUrl"])
    bad_params = dict(valid_params)
    bad_params["vnp_SecureHash"] = "0" * 128

    bad_return = api_client.get("/api/public/payments/vnpay/return", params=bad_params)
    assert_api_error(bad_return, 400, "INVALID")

    bad_ipn = api_client.get("/api/public/payments/vnpay/ipn", params=bad_params)
    assert bad_ipn.status_code == 200, bad_ipn.text
    assert bad_ipn.json()["RspCode"] == "97"

    # 8. Valid VNPay IPN -> Order becomes PAID & SellerOrder becomes CONFIRMED
    good_ipn = api_client.get("/api/public/payments/vnpay/ipn", params=valid_params)
    assert good_ipn.status_code == 200, good_ipn.text
    assert good_ipn.json()["RspCode"] == "00"

    good_return = api_client.get("/api/public/payments/vnpay/return", params=valid_params)
    assert good_return.status_code == 200, good_return.text
    assert good_return.json()["orderId"] == order_id
    assert good_return.json()["status"] == "SUCCEEDED"

    paid_order = cust_client.get(f"/api/orders/{order_id}").json()
    assert paid_order["status"] == "PAID"
    assert paid_order["shopOrders"][0]["status"] == "CONFIRMED"

    # 9. Seller transitions SellerOrder: PACKING -> SHIPPED -> DELIVERED => Order COMPLETED
    seller_orders = seller_client.get("/api/seller/orders")
    assert seller_orders.status_code == 200, seller_orders.text
    assert any(so["id"] == shop_order_id for so in seller_orders.json())

    for target_status in ("PACKING", "SHIPPED", "DELIVERED"):
        trans_resp = seller_client.patch(
            f"/api/seller/orders/{shop_order_id}/status",
            json={"status": target_status},
        )
        assert trans_resp.status_code == 200, f"{target_status}: {trans_resp.text}"
        assert trans_resp.json()["status"] == target_status

    completed_order = cust_client.get(f"/api/orders/{order_id}").json()
    assert completed_order["status"] == "COMPLETED"
    assert completed_order["shopOrders"][0]["status"] == "DELIVERED"


@pytest.mark.p1
def test_order_cancel_01_releases_reserved_stock(
    api_client: httpx.Client,
    auth_client_factory,
) -> None:
    """ORDER-CANCEL-01 — Hủy đơn hàng đang chờ thanh toán hoàn trả tồn kho đã giữ (reservedQuantity=0)."""
    sku_code = random_sku_code("CANCEL")
    catalog = create_shop_and_product(
        auth_client_factory,
        skus=[
            {
                "skuCode": sku_code,
                "variantDescription": "Standard",
                "price": "100000.00",
                "initialStock": 5,
                "status": "ACTIVE",
            }
        ],
    )
    product_id = catalog["product"]["id"]
    sku_id = catalog["skus"][0]["id"]

    cust_client, _ = auth_client_factory(Role.CUSTOMER)
    cart = cust_client.post("/api/cart/items", json={"skuId": sku_id, "quantity": 3}).json()
    cart_item_id = cart["items"][0]["itemId"]

    addr = cust_client.post(
        "/api/addresses",
        json={
            "recipientName": "Cancel Tester",
            "phone": "0904445566",
            "street": "22 Vo Van Tan",
            "district": "District 3",
            "city": "Ho Chi Minh",
            "isDefault": True,
        },
    ).json()

    checkout = cust_client.post(
        "/api/orders/checkout",
        headers={"Idempotency-Key": f"cancel-{random_uuid()}"},
        json={
            "cartItemIds": [cart_item_id],
            "addressId": addr["id"],
            "paymentMethod": "VNPAY",
        },
    )
    assert checkout.status_code == 201, checkout.text
    order_id = checkout.json()["id"]

    # Stock should now have reservedQuantity=3, availableStock=2
    during_pub = api_client.get(f"/api/public/products/{product_id}")
    assert during_pub.status_code == 200, during_pub.text
    sku_during = during_pub.json()["skus"][0]
    assert sku_during["reservedQuantity"] == 3
    assert sku_during["availableStock"] == 2

    cancel_resp = cust_client.post(f"/api/orders/{order_id}/cancel")
    assert cancel_resp.status_code == 200, cancel_resp.text
    cancelled = cancel_resp.json()
    assert cancelled["status"] == "CANCELLED"
    assert cancelled["shopOrders"][0]["status"] == "CANCELLED"

    # Stock reservation must be released back to availableStock=5
    after_pub = api_client.get(f"/api/public/products/{product_id}")
    assert after_pub.status_code == 200, after_pub.text
    sku_after = after_pub.json()["skus"][0]
    assert sku_after["reservedQuantity"] == 0
    assert sku_after["availableStock"] == 5
