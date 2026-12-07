import httpx
import pytest

from support.config import DEFAULT_USER_PASSWORD
from support.helpers import assert_api_error
from support.models import Role
from support.unique_data import random_email, random_uuid
from support.user_factory import login_user, register_and_verify_customer


@pytest.mark.p1
def test_auth_reg_01(api_client: httpx.Client) -> None:
    """AUTH-REG-01 — Đăng ký tài khoản mới trả về 201 và verificationToken."""
    email = random_email("reg")
    resp = api_client.post(
        "/api/public/auth/register",
        json={
            "email": email,
            "password": DEFAULT_USER_PASSWORD,
            "fullName": "Nguyen Van A",
            "phone": "0901112233",
        },
    )
    assert resp.status_code == 201, resp.text
    body = resp.json()
    assert body["userId"]
    assert body["email"] == email.lower()
    assert body["fullName"] == "Nguyen Van A"
    assert body["emailVerified"] is False
    assert body["verificationToken"]


@pytest.mark.p2
def test_auth_reg_02_duplicate_email(api_client: httpx.Client) -> None:
    """AUTH-REG-02 — Đăng ký trùng email trả về 409 CONFLICT."""
    email = random_email("dup")
    payload = {
        "email": email,
        "password": DEFAULT_USER_PASSWORD,
        "fullName": "Duplicate User",
        "phone": "0901112234",
    }
    first = api_client.post("/api/public/auth/register", json=payload)
    assert first.status_code == 201, first.text

    second = api_client.post("/api/public/auth/register", json=payload)
    assert_api_error(second, 409, "CONFLICT")


@pytest.mark.p1
def test_auth_verify_01(api_client: httpx.Client) -> None:
    """AUTH-VERIFY-01 — Xác thực email thành công với verificationToken hợp lệ."""
    email = random_email("verify")
    reg = api_client.post(
        "/api/public/auth/register",
        json={
            "email": email,
            "password": DEFAULT_USER_PASSWORD,
            "fullName": "Verify User",
        },
    )
    assert reg.status_code == 201, reg.text
    token = reg.json()["verificationToken"]

    verify = api_client.post("/api/public/auth/verify-email", json={"token": token})
    assert verify.status_code == 200, verify.text
    body = verify.json()
    assert body["verified"] is True
    assert body["email"] == email.lower()


@pytest.mark.p2
def test_auth_verify_02_invalid_token(api_client: httpx.Client) -> None:
    """AUTH-VERIFY-02 — Xác thực email với token không hợp lệ trả về 400 INVALID."""
    resp = api_client.post(
        "/api/public/auth/verify-email",
        json={"token": f"invalid-{random_uuid()}"},
    )
    assert_api_error(resp, 400, "INVALID")


@pytest.mark.p1
def test_auth_login_01_success(api_client: httpx.Client) -> None:
    """AUTH-LOGIN-01 — Đăng nhập hợp lệ trả về 200 cùng accessToken JWT và refreshToken."""
    email, password, user_id = register_and_verify_customer(api_client)
    resp = api_client.post(
        "/api/public/auth/login",
        json={"email": email, "password": password},
    )
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert body["tokenType"] == "Bearer"
    assert body["expiresIn"] > 0
    assert len(body["accessToken"].split(".")) == 3
    assert body["refreshToken"]
    assert body["user"]["id"] == user_id
    assert body["user"]["emailVerified"] is True
    assert "CUSTOMER" in body["user"]["roles"]


@pytest.mark.p1
def test_auth_login_02_wrong_password(api_client: httpx.Client) -> None:
    """AUTH-LOGIN-02 — Sai mật khẩu trả về 401 UNAUTHORIZED."""
    email, _, _ = register_and_verify_customer(api_client)
    resp = api_client.post(
        "/api/public/auth/login",
        json={"email": email, "password": "WrongPassword@999"},
    )
    assert_api_error(resp, 401, "UNAUTHORIZED")


@pytest.mark.p2
def test_auth_google_01(api_client: httpx.Client) -> None:
    """AUTH-GOOGLE-01 — Đăng nhập Google (mock profile khi không cấu hình OAuth client) trả về 200 và JWT."""
    google_email = random_email("google")
    resp = api_client.post(
        "/api/public/auth/google",
        json={
            "email": google_email,
            "fullName": "Google Tester",
            "googleSub": f"sub-{random_uuid()}",
        },
    )
    assert resp.status_code == 200, resp.text
    body = resp.json()
    assert len(body["accessToken"].split(".")) == 3
    assert body["refreshToken"]
    assert body["user"]["email"] == google_email.lower()
    assert body["user"]["emailVerified"] is True


@pytest.mark.p1
def test_auth_refresh_01_rotation(api_client: httpx.Client) -> None:
    """AUTH-REFRESH-01 — Refresh token rotation cấp token mới và thu hồi refresh token cũ (401)."""
    email, password, _ = register_and_verify_customer(api_client)
    auth = login_user(api_client, email, password)
    old_refresh = auth["refreshToken"]

    refresh_resp = api_client.post(
        "/api/public/auth/refresh",
        json={"refreshToken": old_refresh},
    )
    assert refresh_resp.status_code == 200, refresh_resp.text
    rotated = refresh_resp.json()
    assert rotated["accessToken"]
    assert rotated["refreshToken"]
    assert rotated["refreshToken"] != old_refresh

    replay_resp = api_client.post(
        "/api/public/auth/refresh",
        json={"refreshToken": old_refresh},
    )
    assert_api_error(replay_resp, 401, "UNAUTHORIZED")


@pytest.mark.p1
def test_auth_logout_01(api_client: httpx.Client) -> None:
    """AUTH-LOGOUT-01 — Logout trả về 204 và thu hồi refresh token tương ứng."""
    email, password, _ = register_and_verify_customer(api_client)
    auth = login_user(api_client, email, password)

    logout_resp = api_client.post(
        "/api/auth/logout",
        headers={"Authorization": f"Bearer {auth['accessToken']}"},
        json={"refreshToken": auth["refreshToken"]},
    )
    assert logout_resp.status_code == 204, logout_resp.text

    refresh_after = api_client.post(
        "/api/public/auth/refresh",
        json={"refreshToken": auth["refreshToken"]},
    )
    assert_api_error(refresh_after, 401, "UNAUTHORIZED")


@pytest.mark.p2
def test_auth_profile_01_get_and_patch(auth_client_factory) -> None:
    """AUTH-PROFILE-01 — Xem và cập nhật hồ sơ cá nhân (/api/users/me)."""
    client, user = auth_client_factory(Role.CUSTOMER)

    get_resp = client.get("/api/users/me")
    assert get_resp.status_code == 200, get_resp.text
    assert get_resp.json()["email"] == user.email.lower()

    patch_resp = client.patch(
        "/api/users/me",
        json={"fullName": "Updated Customer Name", "phone": "0987654321"},
    )
    assert patch_resp.status_code == 200, patch_resp.text
    patched = patch_resp.json()
    assert patched["fullName"] == "Updated Customer Name"
    assert patched["phone"] == "0987654321"

    reget = client.get("/api/users/me")
    assert reget.status_code == 200
    assert reget.json()["fullName"] == "Updated Customer Name"


@pytest.mark.p2
def test_auth_addr_01_crud(auth_client_factory) -> None:
    """AUTH-ADDR-01 — CRUD địa chỉ giao hàng (/api/addresses)."""
    client, _ = auth_client_factory(Role.CUSTOMER)

    create_resp = client.post(
        "/api/addresses",
        json={
            "recipientName": "Tran Thi B",
            "phone": "0912345678",
            "street": "10 Tran Hung Dao",
            "ward": "Ben Thanh",
            "district": "District 1",
            "city": "Ho Chi Minh",
            "isDefault": True,
        },
    )
    assert create_resp.status_code == 201, create_resp.text
    addr = create_resp.json()
    addr_id = addr["id"]
    assert addr["recipientName"] == "Tran Thi B"
    assert addr["isDefault"] is True

    list_resp = client.get("/api/addresses")
    assert list_resp.status_code == 200, list_resp.text
    assert any(a["id"] == addr_id for a in list_resp.json())

    patch_resp = client.patch(
        f"/api/addresses/{addr_id}",
        json={"recipientName": "Tran Thi B Updated", "street": "20 Nguyen Trai"},
    )
    assert patch_resp.status_code == 200, patch_resp.text
    assert patch_resp.json()["recipientName"] == "Tran Thi B Updated"
    assert patch_resp.json()["street"] == "20 Nguyen Trai"

    del_resp = client.delete(f"/api/addresses/{addr_id}")
    assert del_resp.status_code == 204, del_resp.text

    list_after = client.get("/api/addresses")
    assert list_after.status_code == 200
    assert all(a["id"] != addr_id for a in list_after.json())


@pytest.mark.p1
def test_auth_sec_01_unauthorized_protected(api_client: httpx.Client) -> None:
    """AUTH-SEC-01 — Gọi endpoint bảo vệ không có JWT hoặc JWT sai trả về 401 đúng schema ApiErrorResponse."""
    no_auth = api_client.get("/api/users/me")
    assert_api_error(no_auth, 401, "UNAUTHORIZED")

    bad_auth = api_client.get(
        "/api/users/me",
        headers={"Authorization": "Bearer invalid.jwt.token"},
    )
    assert_api_error(bad_auth, 401, "UNAUTHORIZED")


@pytest.mark.p1
def test_auth_rbac_01_forbidden(auth_client_factory) -> None:
    """AUTH-RBAC-01 — Customer gọi endpoint chỉ dành cho Admin trả về 403 FORBIDDEN."""
    customer_client, _ = auth_client_factory(Role.CUSTOMER)

    roles_resp = customer_client.get("/api/roles")
    assert_api_error(roles_resp, 403, "FORBIDDEN")

    apps_resp = customer_client.get("/api/seller-applications")
    assert_api_error(apps_resp, 403, "FORBIDDEN")
