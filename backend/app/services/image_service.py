from dataclasses import dataclass
from io import BytesIO

from fastapi import UploadFile
from PIL import Image, ImageFilter, ImageOps, ImageStat, UnidentifiedImageError

from app.config import Settings
from app.schemas.common import ImageMeta


ALLOWED_FORMATS = {"JPEG", "PNG", "WEBP"}


class ImageValidationError(Exception):
    """Raised when an uploaded file fails size, format, or integrity validation."""

    def __init__(self, detail: str, error_code: str = "INVALID_IMAGE", status_code: int = 400):
        super().__init__(detail)
        self.detail = detail
        self.error_code = error_code
        self.status_code = status_code


@dataclass
class PreparedImage:
    """In-memory JPEG ready for VLM inference (never persisted on disk)."""

    jpeg_bytes: bytes
    meta: ImageMeta


async def validate_and_prepare_image(upload: UploadFile, settings: Settings) -> PreparedImage:
    """Reads an uploaded image into memory, validates real bytes via Pillow,
    fixes EXIF orientation, resizes longest edge to settings.max_image_dimension_px,
    and re-encodes as clean JPEG.
    """
    max_bytes = settings.max_image_size_mb * 1024 * 1024
    raw_bytes = await upload.read(max_bytes + 1)

    if not raw_bytes:
        raise ImageValidationError(
            detail="The uploaded image file is empty.",
            error_code="EMPTY_IMAGE",
            status_code=400,
        )

    if len(raw_bytes) > max_bytes:
        raise ImageValidationError(
            detail=f"Image exceeds the maximum allowed size of {settings.max_image_size_mb} MB.",
            error_code="IMAGE_TOO_LARGE",
            status_code=413,
        )

    try:
        with Image.open(BytesIO(raw_bytes)) as probe:
            img_format = (probe.format or "").upper()
            probe.verify()
    except (UnidentifiedImageError, OSError, SyntaxError) as exc:
        raise ImageValidationError(
            detail="The uploaded file is not a valid image.",
            error_code="CORRUPT_IMAGE",
            status_code=400,
        ) from exc

    if img_format not in ALLOWED_FORMATS:
        raise ImageValidationError(
            detail=f"Unsupported image format '{img_format or 'unknown'}'. Use JPEG, PNG, or WEBP.",
            error_code="UNSUPPORTED_IMAGE_FORMAT",
            status_code=400,
        )

    with Image.open(BytesIO(raw_bytes)) as image:
        transposed = ImageOps.exif_transpose(image)
        original_width, original_height = transposed.size

        if transposed.mode not in ("RGB", "L"):
            rgb_image = transposed.convert("RGB")
        elif transposed.mode == "L":
            rgb_image = transposed.convert("RGB")
        else:
            rgb_image = transposed.copy()

        max_dim = settings.max_image_dimension_px
        if max(rgb_image.size) > max_dim:
            rgb_image.thumbnail((max_dim, max_dim), Image.Resampling.LANCZOS)

        processed_width, processed_height = rgb_image.size
        output = BytesIO()
        rgb_image.save(output, format="JPEG", quality=78, optimize=False)
        jpeg_bytes = output.getvalue()

    meta = ImageMeta(
        original_width=original_width,
        original_height=original_height,
        processed_width=processed_width,
        processed_height=processed_height,
        processed_size_bytes=len(jpeg_bytes),
        content_type="image/jpeg",
    )
    return PreparedImage(jpeg_bytes=jpeg_bytes, meta=meta)


def analyze_image_quality(jpeg_bytes: bytes) -> dict[str, str | float | int]:
    """Free local Pillow inspection for brightness, contrast, and edge sharpness.

    Used by the Agentic Smart Assist loop to catch dark or blurry photos before
    relying on uncertain visual answers.
    """
    with Image.open(BytesIO(jpeg_bytes)) as img:
        gray = img.convert("L")
        stat = ImageStat.Stat(gray)
        brightness = round(float(stat.mean[0]), 1)
        contrast = round(float(stat.stddev[0]), 1)
        edges = gray.filter(ImageFilter.FIND_EDGES)
        sharpness = round(float(ImageStat.Stat(edges).mean[0]), 1)
        width, height = img.size

    issues: list[str] = []
    if brightness < 45.0:
        issues.append("too_dark")
    elif brightness > 235.0:
        issues.append("overexposed")
    if contrast < 20.0:
        issues.append("low_contrast")
    if sharpness < 5.5:
        issues.append("blurry")

    if not issues:
        status = "good"
        advice = "Lighting and sharpness look acceptable for analysis."
    else:
        status = ",".join(issues)
        advice_parts: list[str] = []
        if "too_dark" in issues:
            advice_parts.append("The image is too dark; turn on the flashlight or move toward light.")
        if "overexposed" in issues:
            advice_parts.append("The image has heavy glare; tilt slightly away from direct light.")
        if "blurry" in issues:
            advice_parts.append("The image appears blurry; hold steady and retake.")
        if "low_contrast" in issues and not advice_parts:
            advice_parts.append("Contrast is low; bring the subject closer.")
        advice = " ".join(advice_parts)

    return {
        "quality_status": status,
        "brightness_mean_0_255": brightness,
        "contrast_stddev": contrast,
        "edge_sharpness": sharpness,
        "width": width,
        "height": height,
        "advice": advice,
    }
