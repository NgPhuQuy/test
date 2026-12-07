from collections.abc import Callable
import hashlib
import hmac
from typing import Any
from urllib.parse import parse_qs, quote_plus, urlparse
import uuid

import httpx

from support.config import VNPAY_HASH_SECRET, VNPAY_TMN_CODE
from support.models import Role, TestUser
from support.unique_data import random_sku_code, random_slug


def assert_api_error(
    response: httpx.Response,
    expected_status: int,
    expected_error: str | None = None,
) -> dict[str, Any]:
    """Kiểm tra response tuân thủ ApiErrorResponse schema của D.1/D.2."""
    assert response.status_code == expected_status, (
        f"Expected HTTP {expected_status}, got {response.status_code}: {response.text}"
    )
    body = response.json()
    assert isinstance(body, dict), f"Expected JSON object, got {type(body)}"
    for key in ("status", "error", "message", "timestamp"):
        assert key in body, f"Missing '{key}' in ApiErrorResponse: {body}"
    assert body["status"] == expected_status, f"Expected body.status={expected_status}, got {body['status']}"
    assert isinstance(body["message"], str) and body["message"], f"Empty error message: {body}"
    assert isinstance(body["timestamp"], str) and body["timestamp"], f"Empty timestamp: {body}"
    if expected_error is not None:
        assert body["error"] == expected_error, f"Expected error={expected_error}, got {body['error']}"
    return body


def create_shop_and_product(
    auth_client_factory: Callable[[Role], tuple[httpx.Client, TestUser]],
    *,
    skus: list[dict[str, Any]] | None = None,
    category_ids: list[str] | None = None,
) -> dict[str, Any]:
    """Tạo Seller -> Shop -> Product (+ SKUs) qua API để tái sử dụng ở các test Cart/Order."""
    seller_client, seller = auth_client_factory(Role.SELLER)
    shop_resp = seller_client.post(
        "/api/shops",
        json={
            "name": f"Shop {random_slug('s')}",
            "description": "Cửa hàng kiểm thử tự động",
            "address": "456 Le Loi, District 1, HCMC",
            "phone": "0908111222",
        },
    )
    assert shop_resp.status_code == 201, f"Create shop failed: {shop_resp.status_code} {shop_resp.text}"
    shop = shop_resp.json()

    sku_payloads = skus or [
        {
            "skuCode": random_sku_code(),
            "variantDescription": "Default Variant",
            "price": "150000.00",
            "initialStock": 20,
            "status": "ACTIVE",
        }
    ]
    product_resp = seller_client.post(
        f"/api/shops/{shop['id']}/products",
        json={
            "name": f"Product {random_slug('p')}",
            "description": "Sản phẩm kiểm thử black-box",
            "status": "ACTIVE",
            "categoryIds": category_ids or [],
            "imageUrls": [],
            "skus": sku_payloads,
        },
    )
    assert product_resp.status_code == 201, f"Create product failed: {product_resp.status_code} {product_resp.text}"
    product = product_resp.json()
    return {
        "seller_client": seller_client,
        "seller": seller,
        "shop": shop,
        "product": product,
        "skus": product["skus"],
    }


def compute_vnpay_signature(
    params: dict[str, str],
    secret: str = VNPAY_HASH_SECRET,
) -> str:
    """Tính chữ ký HMAC-SHA512 khớp 100% với VnPayGateway.java."""
    filtered = {
        k: v
        for k, v in params.items()
        if k not in ("vnp_SecureHash", "vnp_SecureHashType") and v is not None and v != ""
    }
    canonical_parts = [
        f"{quote_plus(k)}={quote_plus(filtered[k])}"
        for k in sorted(filtered.keys())
    ]
    canonical_query = "&".join(canonical_parts)
    return hmac.new(
        secret.encode("utf-8"),
        canonical_query.encode("utf-8"),
        hashlib.sha512,
    ).hexdigest()


def extract_vnpay_query_params(payment_url: str) -> dict[str, str]:
    """Trích xuất các tham số query từ paymentUrl do payment-service tạo ra."""
    parsed = urlparse(payment_url)
    raw_qs = parse_qs(parsed.query, keep_blank_values=False)
    return {k: vals[0] for k, vals in raw_qs.items() if vals}


def build_vnpay_callback_params(
    payment_url: str,
    *,
    response_code: str = "00",
    transaction_status: str = "00",
    transaction_no: str | None = None,
    secret: str = VNPAY_HASH_SECRET,
) -> dict[str, str]:
    """Tạo bộ tham số callback VNPay (/return hoặc /ipn) có chữ ký hợp lệ."""
    url_params = extract_vnpay_query_params(payment_url)
    resolved_txn_no = transaction_no or f"14{uuid.uuid4().int % 10**10:010d}"
    callback_params = {
        "vnp_TmnCode": url_params.get("vnp_TmnCode", VNPAY_TMN_CODE),
        "vnp_Amount": url_params["vnp_Amount"],
        "vnp_BankCode": "NCB",
        "vnp_OrderInfo": url_params.get("vnp_OrderInfo", "Thanh toan don hang"),
        "vnp_PayDate": "20260401120000",
        "vnp_ResponseCode": response_code,
        "vnp_TransactionNo": resolved_txn_no,
        "vnp_TransactionStatus": transaction_status,
        "vnp_TxnRef": url_params["vnp_TxnRef"],
    }
    callback_params["vnp_SecureHash"] = compute_vnpay_signature(callback_params, secret=secret)
    return callback_params
