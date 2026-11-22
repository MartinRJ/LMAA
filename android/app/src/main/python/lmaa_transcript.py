"""Local youtube-transcript-api adapter used through the Chaquopy bridge."""

from __future__ import annotations

import json
import re
from collections.abc import Iterable
from contextlib import suppress
from typing import Any

from youtube_transcript_api import YouTubeTranscriptApi
from youtube_transcript_api._errors import (
    AgeRestricted,
    InvalidVideoId,
    IpBlocked,
    NoTranscriptFound,
    RequestBlocked,
    TranscriptsDisabled,
    VideoUnavailable,
    VideoUnplayable,
    YouTubeDataUnparsable,
    YouTubeRequestFailed,
)

_VIDEO_ID_PATTERN = re.compile(r"^[A-Za-z0-9_-]{11}$")
_LANGUAGE_CODE_PATTERN = re.compile(r"^[A-Za-z]{2,3}(?:-[A-Za-z0-9]{2,8})?$")
_DEFAULT_LANGUAGES = ("de", "de-DE", "en", "en-US", "en-GB")
_CONTROL_CHAR_PATTERN = re.compile(r"[\x00-\x1f\x7f-\x9f\u2028\u2029]")
_WHITESPACE_PATTERN = re.compile(r"\s+")
_MAX_VIDEO_TITLE_LENGTH = 300
_MAX_VIDEO_AUTHOR_LENGTH = 200


def fetch_transcript_json(video_id: str, language_codes_csv: str = "de,en") -> str:
    """Fetch and normalize a transcript without exposing exception text."""
    try:
        language_codes = _parse_language_codes(language_codes_csv)
        document = _fetch_transcript(video_id, language_codes, YouTubeTranscriptApi())
        payload: dict[str, Any] = {"status": "ok", **document}
    except Exception as exc:  # noqa: BLE001
        # No Python exception or provider text may cross the Kotlin boundary.
        payload = {"status": "error", "error": _error_code(exc)}
    return json.dumps(payload, ensure_ascii=False, separators=(",", ":"))


def _fetch_transcript(
    video_id: str,
    language_codes: Iterable[str],
    api: Any,
) -> dict[str, Any]:
    if not isinstance(video_id, str) or not _VIDEO_ID_PATTERN.fullmatch(video_id):
        raise InvalidVideoId(video_id)

    preferred_languages = tuple(language_codes) or _DEFAULT_LANGUAGES
    captured_metadata: list[tuple[str | None, str | None]] = []
    fetcher, original_fetch_innertube = _attach_innertube_metadata_tap(
        api, captured_metadata
    )
    try:
        available_transcripts = api.list(video_id)
    finally:
        _detach_innertube_metadata_tap(fetcher, original_fetch_innertube)

    transcript = available_transcripts.find_transcript(preferred_languages)
    fetched = transcript.fetch()
    segments = [
        {
            "text": snippet.text,
            "startSeconds": float(snippet.start),
            "durationSeconds": float(snippet.duration),
        }
        for snippet in fetched
    ]
    if not segments:
        raise NoTranscriptFound(video_id, preferred_languages, available_transcripts)

    document: dict[str, Any] = {
        "videoId": video_id,
        "languageCode": fetched.language_code,
        "isGenerated": bool(fetched.is_generated),
        "provider": "youtube-transcript-api",
        "segments": segments,
    }
    if captured_metadata:
        video_title, video_author = captured_metadata[-1]
        if video_title is not None:
            document["video_title"] = video_title
        if video_author is not None:
            document["video_author"] = video_author
    return document


def _attach_innertube_metadata_tap(
    api: Any,
    captured: list[tuple[str | None, str | None]],
) -> tuple[Any, Any]:
    try:
        fetcher = getattr(api, "_fetcher", None)
        original = getattr(fetcher, "_fetch_innertube_data", None)
        if fetcher is None or not callable(original):
            return None, None

        def _wrapped_fetch_innertube_data(video_id: str, api_key: str) -> Any:
            data = original(video_id, api_key)
            with suppress(Exception):
                captured.append(_extract_video_details(data))
            return data

        fetcher._fetch_innertube_data = _wrapped_fetch_innertube_data
        return fetcher, original
    except Exception:  # noqa: BLE001
        return None, None


def _detach_innertube_metadata_tap(fetcher: Any, original: Any) -> None:
    if fetcher is None or original is None:
        return
    with suppress(Exception):
        fetcher._fetch_innertube_data = original


def _extract_video_details(innertube_data: Any) -> tuple[str | None, str | None]:
    try:
        if not isinstance(innertube_data, dict):
            return None, None
        video_details = innertube_data.get("videoDetails")
        if not isinstance(video_details, dict):
            return None, None
        title = _sanitize_metadata_text(
            video_details.get("title"), _MAX_VIDEO_TITLE_LENGTH
        )
        author = _sanitize_metadata_text(
            video_details.get("author"), _MAX_VIDEO_AUTHOR_LENGTH
        )
        return title, author
    except Exception:  # noqa: BLE001
        return None, None


def _sanitize_metadata_text(value: Any, max_length: int) -> str | None:
    if not isinstance(value, str):
        return None
    cleaned = _CONTROL_CHAR_PATTERN.sub(" ", value)
    cleaned = _WHITESPACE_PATTERN.sub(" ", cleaned).strip()
    if not cleaned:
        return None
    if len(cleaned) > max_length:
        cleaned = cleaned[:max_length].rstrip()
    return cleaned or None


def _parse_language_codes(value: str) -> tuple[str, ...]:
    if not isinstance(value, str):
        return _DEFAULT_LANGUAGES
    parsed = tuple(
        code
        for raw_code in value.split(",")
        if (code := raw_code.strip()) and _LANGUAGE_CODE_PATTERN.fullmatch(code)
    )
    return parsed or _DEFAULT_LANGUAGES


def _error_code(exc: Exception) -> str:
    if isinstance(exc, InvalidVideoId):
        return "INVALID_VIDEO_ID"
    if isinstance(exc, TranscriptsDisabled):
        return "TRANSCRIPTS_DISABLED"
    if isinstance(exc, NoTranscriptFound):
        return "NO_TRANSCRIPT"
    if isinstance(exc, (AgeRestricted, VideoUnavailable, VideoUnplayable)):
        return "VIDEO_UNAVAILABLE"
    if isinstance(exc, (RequestBlocked, IpBlocked)):
        return "REQUEST_BLOCKED"
    if isinstance(exc, (YouTubeRequestFailed, YouTubeDataUnparsable)):
        return "REQUEST_FAILED"
    return "INTERNAL_ERROR"
