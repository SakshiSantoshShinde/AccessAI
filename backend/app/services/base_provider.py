from abc import ABC, abstractmethod
from dataclasses import dataclass

from app.schemas.visual import ConversationTurn, SupportedLanguage
from app.services.image_service import PreparedImage


@dataclass
class ProviderTextResult:
    text: str
    provider: str
    model: str


class VisionProvider(ABC):
    """Modular provider contract so VLMs can be swapped via environment config."""

    provider_name: str
    model_name: str

    @abstractmethod
    async def describe_scene(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> ProviderTextResult: ...

    @abstractmethod
    async def identify_objects_json(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> ProviderTextResult: ...

    @abstractmethod
    async def answer_question(
        self,
        image: PreparedImage,
        question: str,
        history: list[ConversationTurn],
        language: SupportedLanguage,
    ) -> ProviderTextResult: ...

    @abstractmethod
    async def read_text(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> ProviderTextResult: ...

    @abstractmethod
    async def summarize_text(
        self,
        text: str,
        language: SupportedLanguage,
    ) -> ProviderTextResult: ...

    @abstractmethod
    async def identify_currency_json(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> ProviderTextResult: ...
