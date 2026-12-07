import os

DEFAULT_BASE_URL = "http://localhost:8080"
DEFAULT_TIMEOUT_SECONDS = 10.0

ADMIN_EMAIL = os.getenv("TEST_ADMIN_EMAIL", "admin@eeasyshopping.local")
ADMIN_PASSWORD = os.getenv("TEST_ADMIN_PASSWORD", "Admin@123456")
DEFAULT_USER_PASSWORD = os.getenv("TEST_USER_PASSWORD", "TestPass@1234")

VNPAY_TMN_CODE = os.getenv("VNPAY_TMN_CODE", "DEMO_TMN")
VNPAY_HASH_SECRET = os.getenv("VNPAY_HASH_SECRET", "DEMO_VNPAY_HASH_SECRET_2026")
SERVICE_AUTH_TOKEN = os.getenv("SERVICE_AUTH_TOKEN", "eeasy-internal-service-token-2026")


def get_base_url(cli_override: str | None = None) -> str:
    """Ưu tiên --base-url > biến môi trường BASE_URL > mặc định http://localhost:8080."""
    url = cli_override or os.getenv("BASE_URL") or DEFAULT_BASE_URL
    return url.rstrip("/")
