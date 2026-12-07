import pytest

from support.helpers import assert_api_error, create_shop_and_product
from support.models import Role
from support.unique_data import random_sku_code


@pytest.mark.p1
def test_cart_lazy_01_empty_cart(auth_client_factory) -> None:
    """CART-LAZY-01 — Lazy creation: GET /api/cart trên user mới trả về cartId=null và items=[]."""
    cust_client, _ = auth_client_factory(Role.CUSTOMER)
    resp = cust_client.get("/api/cart")
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["cartId"] is None
    assert body["items"] == []


@pytest.mark.p1
def test_cart_add_01_add_and_merge_quantity(auth_client_factory) -> None:
    """CART-ADD-01 — Thêm SKU vào giỏ hàng (200) và cộng dồn số lượng khi thêm trùng SKU."""
    catalog = create_shop_and_product(auth_client_factory)
    sku_id = catalog["skus"][0]["id"]
    cust_client, _ = auth_client_factory(Role.CUSTOMER)

    first = cust_client.post("/api/cart/items", json={"skuId": sku_id, "quantity": 2})
    assert first.status_code == 200, first.text
    first_body = first.json()
    assert first_body["cartId"] is not None
    assert len(first_body["items"]) == 1
    item = first_body["items"][0]
    assert item["skuId"] == sku_id
    assert item["quantity"] == 2
    assert item["version"] == 0
    assert item["availabilityStatus"] == "AVAILABLE"
    assert item["priceUnavailable"] is False
    assert float(item["estimatedUnitPrice"]) == 150000.0

    merged = cust_client.post("/api/cart/items", json={"skuId": sku_id, "quantity": 3})
    assert merged.status_code == 200, merged.text
    merged_items = merged.json()["items"]
    assert len(merged_items) == 1
    assert merged_items[0]["quantity"] == 5


@pytest.mark.p2
@pytest.mark.parametrize("bad_quantity", [0, -1, 101, 2.5])
def test_cart_add_02_invalid_quantity(auth_client_factory, bad_quantity) -> None:
    """CART-ADD-02 — Số lượng không hợp lệ (0, -1, 101, số thập phân 2.5) bị từ chối với 400 INVALID."""
    catalog = create_shop_and_product(auth_client_factory)
    sku_id = catalog["skus"][0]["id"]
    cust_client, _ = auth_client_factory(Role.CUSTOMER)

    resp = cust_client.post("/api/cart/items", json={"skuId": sku_id, "quantity": bad_quantity})
    assert_api_error(resp, 400, "INVALID")


@pytest.mark.p2
def test_cart_add_03_merge_exceeds_max_100(auth_client_factory) -> None:
    """CART-ADD-03 — Cộng dồn số lượng vượt quá giới hạn 100 trả về 409 CONFLICT."""
    catalog = create_shop_and_product(auth_client_factory)
    sku_id = catalog["skus"][0]["id"]
    cust_client, _ = auth_client_factory(Role.CUSTOMER)

    ok_resp = cust_client.post("/api/cart/items", json={"skuId": sku_id, "quantity": 60})
    assert ok_resp.status_code == 200, ok_resp.text

    overflow_resp = cust_client.post("/api/cart/items", json={"skuId": sku_id, "quantity": 41})
    assert_api_error(overflow_resp, 409, "CONFLICT")


@pytest.mark.p1
def test_cart_upd_01_cas_version_and_stale_conflict(auth_client_factory) -> None:
    """CART-UPD-01 — PATCH /api/cart/items/{itemId} với expectedVersion hợp lệ (200) và stale version (409)."""
    catalog = create_shop_and_product(auth_client_factory)
    sku_id = catalog["skus"][0]["id"]
    cust_client, _ = auth_client_factory(Role.CUSTOMER)

    added = cust_client.post("/api/cart/items", json={"skuId": sku_id, "quantity": 2}).json()
    item = added["items"][0]
    item_id = item["itemId"]
    v0 = item["version"]

    updated = cust_client.patch(
        f"/api/cart/items/{item_id}",
        json={"quantity": 4, "expectedVersion": v0},
    )
    assert updated.status_code == 200, updated.text
    upd_item = updated.json()["items"][0]
    assert upd_item["quantity"] == 4
    assert upd_item["version"] == v0 + 1

    stale = cust_client.patch(
        f"/api/cart/items/{item_id}",
        json={"quantity": 6, "expectedVersion": v0},
    )
    assert_api_error(stale, 409, "CONFLICT")


@pytest.mark.p2
def test_cart_upd_02_missing_expected_version(auth_client_factory) -> None:
    """CART-UPD-02 — Thiếu expectedVersion khi PATCH giỏ hàng trả về 400 INVALID."""
    catalog = create_shop_and_product(auth_client_factory)
    sku_id = catalog["skus"][0]["id"]
    cust_client, _ = auth_client_factory(Role.CUSTOMER)

    added = cust_client.post("/api/cart/items", json={"skuId": sku_id, "quantity": 2}).json()
    item_id = added["items"][0]["itemId"]

    resp = cust_client.patch(f"/api/cart/items/{item_id}", json={"quantity": 3})
    assert_api_error(resp, 400, "INVALID")


@pytest.mark.p2
def test_cart_upd_03_decrease_quantity(auth_client_factory) -> None:
    """CART-UPD-03 — Giảm số lượng sản phẩm trong giỏ với expectedVersion hiện tại trả về 200."""
    catalog = create_shop_and_product(auth_client_factory)
    sku_id = catalog["skus"][0]["id"]
    cust_client, _ = auth_client_factory(Role.CUSTOMER)

    added = cust_client.post("/api/cart/items", json={"skuId": sku_id, "quantity": 5}).json()
    item = added["items"][0]

    decreased = cust_client.patch(
        f"/api/cart/items/{item['itemId']}",
        json={"quantity": 2, "expectedVersion": item["version"]},
    )
    assert decreased.status_code == 200, decreased.text
    assert decreased.json()["items"][0]["quantity"] == 2


@pytest.mark.p2
def test_cart_del_01_idempotent_delete_and_clear(auth_client_factory) -> None:
    """CART-DEL-01 — Xóa item idempotent (204 hai lần) và xóa toàn bộ giỏ hàng (204)."""
    catalog = create_shop_and_product(
        auth_client_factory,
        skus=[
            {
                "skuCode": random_sku_code("DEL-A"),
                "variantDescription": "A",
                "price": "100000.00",
                "initialStock": 10,
                "status": "ACTIVE",
            },
            {
                "skuCode": random_sku_code("DEL-B"),
                "variantDescription": "B",
                "price": "200000.00",
                "initialStock": 10,
                "status": "ACTIVE",
            },
        ],
    )
    sku_a = catalog["skus"][0]["id"]
    sku_b = catalog["skus"][1]["id"]
    cust_client, _ = auth_client_factory(Role.CUSTOMER)

    cust_client.post("/api/cart/items", json={"skuId": sku_a, "quantity": 1})
    cart_resp = cust_client.post("/api/cart/items", json={"skuId": sku_b, "quantity": 1})
    assert cart_resp.status_code == 200
    items = cart_resp.json()["items"]
    item_a_id = next(i["itemId"] for i in items if i["skuId"] == sku_a)

    del_1 = cust_client.delete(f"/api/cart/items/{item_a_id}")
    assert del_1.status_code == 204, del_1.text

    del_2 = cust_client.delete(f"/api/cart/items/{item_a_id}")
    assert del_2.status_code == 204, del_2.text

    clear_resp = cust_client.delete("/api/cart/items")
    assert clear_resp.status_code == 204, clear_resp.text

    after = cust_client.get("/api/cart")
    assert after.status_code == 200
    assert after.json()["items"] == []


@pytest.mark.p1
def test_cart_iso_01_cross_user_isolation(auth_client_factory) -> None:
    """CART-ISO-01 — User B thao tác trên itemId của User A trả về 404 NOT_FOUND."""
    catalog = create_shop_and_product(auth_client_factory)
    sku_id = catalog["skus"][0]["id"]

    client_a, _ = auth_client_factory(Role.CUSTOMER)
    client_b, _ = auth_client_factory(Role.CUSTOMER)

    cart_a = client_a.post("/api/cart/items", json={"skuId": sku_id, "quantity": 1}).json()
    item_a_id = cart_a["items"][0]["itemId"]

    patch_b = client_b.patch(
        f"/api/cart/items/{item_a_id}",
        json={"quantity": 2, "expectedVersion": 0},
    )
    assert_api_error(patch_b, 404, "NOT_FOUND")

    del_b = client_b.delete(f"/api/cart/items/{item_a_id}")
    assert_api_error(del_b, 404, "NOT_FOUND")
