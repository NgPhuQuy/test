import uuid


def random_email(prefix: str = "bbt") -> str:
    """Sinh email duy nhất cho mỗi lần chạy để các test không dính nhau."""
    return f"{prefix}-{uuid.uuid4()}@example.test"


def random_uuid() -> str:
    return str(uuid.uuid4())


def random_slug(prefix: str = "item") -> str:
    """Sinh slug/mã ngắn duy nhất."""
    return f"{prefix}-{uuid.uuid4().hex[:12]}"


def random_sku_code(prefix: str = "SKU") -> str:
    """Sinh mã SKU duy nhất."""
    return f"{prefix}-{uuid.uuid4().hex[:10].upper()}"
