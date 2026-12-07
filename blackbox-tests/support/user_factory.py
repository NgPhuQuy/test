import httpx

from support.config import ADMIN_EMAIL, ADMIN_PASSWORD, DEFAULT_USER_PASSWORD
from support.models import Role, TestUser
from support.unique_data import random_email, random_slug


def register_and_verify_customer(
    client: httpx.Client,
    *,
    email: str | None = None,
    password: str = DEFAULT_USER_PASSWORD,
    full_name: str = "Test Customer",
    phone: str = "0901234567",
) -> tuple[str, str, str]:
    """Đăng ký tài khoản CUSTOMER và xác thực email qua API. Trả về (email, password, user_id)."""
    target_email = email or random_email("customer")
    reg_resp = client.post(
        "/api/public/auth/register",
        json={
            "email": target_email,
            "password": password,
            "fullName": full_name,
            "phone": phone,
        },
    )
    assert reg_resp.status_code == 201, f"Register failed: {reg_resp.status_code} {reg_resp.text}"
    reg_data = reg_resp.json()
    verification_token = reg_data["verificationToken"]
    user_id = reg_data["userId"]

    verify_resp = client.post(
        "/api/public/auth/verify-email",
        json={"token": verification_token},
    )
    assert verify_resp.status_code == 200, f"Verify failed: {verify_resp.status_code} {verify_resp.text}"
    assert verify_resp.json().get("verified") is True
    return target_email, password, user_id


def login_user(client: httpx.Client, email: str, password: str) -> dict:
    """Đăng nhập qua /api/public/auth/login và trả về AuthResponse JSON."""
    resp = client.post(
        "/api/public/auth/login",
        json={"email": email, "password": password},
    )
    assert resp.status_code == 200, f"Login failed for {email}: {resp.status_code} {resp.text}"
    return resp.json()


def create_user(client: httpx.Client, role: Role = Role.CUSTOMER) -> TestUser:
    """Tạo user và lấy JWT token theo Role chỉ thông qua API (không ghi DB)."""
    if role == Role.ADMIN:
        auth = login_user(client, ADMIN_EMAIL, ADMIN_PASSWORD)
        return TestUser(
            email=ADMIN_EMAIL,
            password=ADMIN_PASSWORD,
            token=auth["accessToken"],
            role=Role.ADMIN,
            user_id=auth["user"]["id"],
            refresh_token=auth["refreshToken"],
        )

    if role == Role.CUSTOMER:
        email, password, user_id = register_and_verify_customer(client)
        auth = login_user(client, email, password)
        return TestUser(
            email=email,
            password=password,
            token=auth["accessToken"],
            role=Role.CUSTOMER,
            user_id=user_id,
            refresh_token=auth["refreshToken"],
        )

    if role == Role.SELLER:
        email, password, user_id = register_and_verify_customer(client, full_name="Test Seller")
        customer_auth = login_user(client, email, password)
        customer_headers = {"Authorization": f"Bearer {customer_auth['accessToken']}"}

        app_resp = client.post(
            "/api/seller-applications",
            headers=customer_headers,
            json={
                "shopName": f"Shop {random_slug('app')}",
                "businessLicense": f"BL-{random_slug('lic')}",
                "idCardNumber": "079099001234",
                "taxCode": "0312345678",
                "contactPhone": "0909888777",
                "address": "123 Nguyen Hue, District 1, HCMC",
            },
        )
        assert app_resp.status_code == 201, f"Seller application failed: {app_resp.status_code} {app_resp.text}"
        application_id = app_resp.json()["id"]

        admin_auth = login_user(client, ADMIN_EMAIL, ADMIN_PASSWORD)
        admin_headers = {"Authorization": f"Bearer {admin_auth['accessToken']}"}
        approve_resp = client.post(
            f"/api/seller-applications/{application_id}/approve",
            headers=admin_headers,
        )
        assert approve_resp.status_code == 200, (
            f"Seller application approve failed: {approve_resp.status_code} {approve_resp.text}"
        )
        assert approve_resp.json()["status"] == "APPROVED"

        seller_auth = login_user(client, email, password)
        assert "SELLER" in seller_auth["user"]["roles"], (
            f"Expected SELLER role after approval, got: {seller_auth['user']['roles']}"
        )
        return TestUser(
            email=email,
            password=password,
            token=seller_auth["accessToken"],
            role=Role.SELLER,
            user_id=user_id,
            refresh_token=seller_auth["refreshToken"],
        )

    raise ValueError(f"Unsupported role: {role}")
