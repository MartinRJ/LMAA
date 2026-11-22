from __future__ import annotations

import json
import sys
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import Mock

sys.path.insert(0, str(Path(__file__).parents[2] / "main" / "python"))

import lmaa_transcript


def test_fetch_transcript_json_normalizes_synthetic_segments(monkeypatch) -> None:
    fetched = [SimpleNamespace(text="Synthetic", start=1.5, duration=2.0)]

    class FakeFetched(list):
        language_code = "de"
        is_generated = False

    selected = Mock()
    selected.fetch.return_value = FakeFetched(fetched)
    transcript_list = Mock()
    transcript_list.find_transcript.return_value = selected
    api = Mock()
    api.list.return_value = transcript_list
    monkeypatch.setattr(lmaa_transcript, "YouTubeTranscriptApi", lambda: api)

    payload = json.loads(lmaa_transcript.fetch_transcript_json("ABCDEFGHIJK", "de,en"))

    assert payload == {
        "status": "ok",
        "videoId": "ABCDEFGHIJK",
        "languageCode": "de",
        "isGenerated": False,
        "provider": "youtube-transcript-api",
        "segments": [
            {"text": "Synthetic", "startSeconds": 1.5, "durationSeconds": 2.0}
        ],
    }
    transcript_list.find_transcript.assert_called_once_with(("de", "en"))


def test_invalid_video_id_is_rejected_before_network(monkeypatch) -> None:
    api = Mock()
    monkeypatch.setattr(lmaa_transcript, "YouTubeTranscriptApi", lambda: api)

    payload = json.loads(lmaa_transcript.fetch_transcript_json("invalid", "de,en"))

    assert payload == {"status": "error", "error": "INVALID_VIDEO_ID"}
    api.list.assert_not_called()


def test_language_codes_are_filtered_and_defaulted() -> None:
    assert lmaa_transcript._parse_language_codes("de, en-US,../../bad") == (
        "de",
        "en-US",
    )
    assert lmaa_transcript._parse_language_codes("../../bad") == (
        "de",
        "de-DE",
        "en",
        "en-US",
        "en-GB",
    )


def _mock_http_response(
    *,
    status_code: int = 200,
    text: str = "",
    json_data: dict | None = None,
) -> Mock:
    response = Mock()
    response.status_code = status_code
    response.text = text
    response.raise_for_status.return_value = None
    if json_data is not None:
        response.json.return_value = json_data
    return response


def _build_session_for_innertube(innertube_payload: dict) -> Mock:
    watch_html = '<html><script>"INNERTUBE_API_KEY":"synthetic_key_123"</script></html>'
    caption_xml = '<transcript><text start="1.5" dur="2.0">Synthetischer Inhalt</text></transcript>'
    session = Mock()
    session.headers = {}
    session.cookies = Mock()
    session.get.side_effect = [
        _mock_http_response(text=watch_html),
        _mock_http_response(text=caption_xml),
    ]
    session.post.return_value = _mock_http_response(json_data=innertube_payload)
    return session


def _base_innertube_payload(video_details: object = None, include_key: bool = True) -> dict:
    payload: dict = {
        "playabilityStatus": {"status": "OK"},
        "captions": {
            "playerCaptionsTracklistRenderer": {
                "captionTracks": [
                    {
                        "baseUrl": "https://www.youtube.com/api/timedtext?v=ABCDEFGHIJK&lang=de",
                        "name": {"runs": [{"text": "Deutsch"}]},
                        "languageCode": "de",
                    }
                ]
            }
        },
    }
    if include_key:
        payload["videoDetails"] = video_details
    return payload


def test_real_transcript_list_fetcher_extracts_video_details_with_single_innertube_call(
    monkeypatch,
) -> None:
    from youtube_transcript_api import YouTubeTranscriptApi

    session = _build_session_for_innertube(
        _base_innertube_payload(
            video_details={
                "videoId": "ABCDEFGHIJK",
                "title": "Synthetischer Videotitel",
                "author": "Synthetischer Kanal",
            }
        )
    )
    monkeypatch.setattr(
        lmaa_transcript,
        "YouTubeTranscriptApi",
        lambda: YouTubeTranscriptApi(http_client=session),
    )

    payload = json.loads(lmaa_transcript.fetch_transcript_json("ABCDEFGHIJK", "de,en"))

    assert payload["status"] == "ok"
    assert payload["videoId"] == "ABCDEFGHIJK"
    assert payload["video_title"] == "Synthetischer Videotitel"
    assert payload["video_author"] == "Synthetischer Kanal"
    assert payload["segments"] == [
        {"text": "Synthetischer Inhalt", "startSeconds": 1.5, "durationSeconds": 2.0}
    ]
    assert session.post.call_count == 1
    assert session.get.call_count == 2


def test_missing_or_malformed_video_details_never_breaks_transcript(monkeypatch) -> None:
    from youtube_transcript_api import YouTubeTranscriptApi

    cases = [
        _base_innertube_payload(include_key=False),
        _base_innertube_payload(video_details=None),
        _base_innertube_payload(video_details="not-a-dict"),
        _base_innertube_payload(video_details=["unexpected"]),
        _base_innertube_payload(video_details={"title": 12345, "author": {"nested": True}}),
        _base_innertube_payload(video_details={"title": "   \r\n\t  ", "author": "\x00\x1f"}),
    ]

    for innertube_payload in cases:
        session = _build_session_for_innertube(innertube_payload)
        monkeypatch.setattr(
            lmaa_transcript,
            "YouTubeTranscriptApi",
            lambda s=session: YouTubeTranscriptApi(http_client=s),
        )

        payload = json.loads(lmaa_transcript.fetch_transcript_json("ABCDEFGHIJK", "de"))

        assert payload["status"] == "ok"
        assert payload["segments"] == [
            {"text": "Synthetischer Inhalt", "startSeconds": 1.5, "durationSeconds": 2.0}
        ]
        assert payload.get("video_title") is None
        assert payload.get("video_author") is None
        assert session.post.call_count == 1


def test_video_details_sanitizes_control_chars_whitespace_and_lengths(monkeypatch) -> None:
    from youtube_transcript_api import YouTubeTranscriptApi

    raw_title = "  Zeile 1\r\n\tZeile 2\x00\x07 " + ("T" * 400)
    raw_author = "\nKanal\u2028Name\x1f  " + ("A" * 250)
    session = _build_session_for_innertube(
        _base_innertube_payload(
            video_details={"title": raw_title, "author": raw_author}
        )
    )
    monkeypatch.setattr(
        lmaa_transcript,
        "YouTubeTranscriptApi",
        lambda: YouTubeTranscriptApi(http_client=session),
    )

    payload = json.loads(lmaa_transcript.fetch_transcript_json("ABCDEFGHIJK", "de"))

    assert payload["status"] == "ok"
    title = payload["video_title"]
    author = payload["video_author"]
    assert title.startswith("Zeile 1 Zeile 2 ")
    assert len(title) <= 300
    assert "\n" not in title and "\r" not in title and "\x00" not in title and "\x07" not in title
    assert author.startswith("Kanal Name ")
    assert len(author) <= 200
    assert "\n" not in author and "\u2028" not in author and "\x1f" not in author


def test_fetcher_metadata_extraction_failure_is_isolated(monkeypatch) -> None:
    from youtube_transcript_api import YouTubeTranscriptApi

    session = _build_session_for_innertube(
        _base_innertube_payload(video_details={"title": "Titel", "author": "Kanal"})
    )
    monkeypatch.setattr(
        lmaa_transcript,
        "YouTubeTranscriptApi",
        lambda: YouTubeTranscriptApi(http_client=session),
    )

    def _boom(_data: object) -> tuple[str | None, str | None]:
        raise RuntimeError("synthetic extractor failure")

    monkeypatch.setattr(lmaa_transcript, "_extract_video_details", _boom)

    payload = json.loads(lmaa_transcript.fetch_transcript_json("ABCDEFGHIJK", "de"))

    assert payload["status"] == "ok"
    assert payload["segments"] == [
        {"text": "Synthetischer Inhalt", "startSeconds": 1.5, "durationSeconds": 2.0}
    ]
    assert payload.get("video_title") is None
    assert payload.get("video_author") is None
