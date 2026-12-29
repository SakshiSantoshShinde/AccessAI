import asyncio
import json
import time
from typing import Any

from app.config import Settings
from app.schemas.visual import AgentAssistResponse, AgentStep, SupportedLanguage
from app.services import prompts
from app.services.ai_service import AiServiceError, _elapsed_ms, build_vision_provider
from app.services.base_provider import VisionProvider
from app.services.gemini_provider import GeminiVisionProvider
from app.services.image_service import PreparedImage, analyze_image_quality


def _tool_declarations(types_module: Any) -> Any:
    """Declares the 5 assistive tools available to the Gemini Smart Agent."""
    return types_module.Tool(
        function_declarations=[
            types_module.FunctionDeclaration(
                name="check_image_quality",
                description=(
                    "Inspects brightness, contrast, blur/sharpness, and resolution locally in Python. "
                    "Always call this first before deciding what else to analyze."
                ),
                parameters_json_schema={"type": "object", "properties": {}},
            ),
            types_module.FunctionDeclaration(
                name="read_visible_text",
                description=(
                    "Transcribes visible printed or handwritten text such as labels, medicine strips, "
                    "notices, receipts, or signs."
                ),
                parameters_json_schema={"type": "object", "properties": {}},
            ),
            types_module.FunctionDeclaration(
                name="detect_objects_layout",
                description=(
                    "Identifies everyday objects, people, food items, and their left/center/right spatial positions."
                ),
                parameters_json_schema={"type": "object", "properties": {}},
            ),
            types_module.FunctionDeclaration(
                name="identify_indian_currency",
                description=(
                    "Identifies Indian Rupee currency notes (₹10, ₹20, ₹50, ₹100, ₹200, ₹500) "
                    "without guessing if folded or unclear."
                ),
                parameters_json_schema={"type": "object", "properties": {}},
            ),
            types_module.FunctionDeclaration(
                name="summarize_for_speech",
                description="Condenses long extracted text into 2 to 3 concise spoken sentences.",
                parameters_json_schema={
                    "type": "object",
                    "properties": {
                        "text": {
                            "type": "string",
                            "description": "The text to summarize concisely for text-to-speech.",
                        }
                    },
                    "required": ["text"],
                },
            ),
        ]
    )


class AgentService:
    """Autonomous multi-tool Agentic AI service (max_steps=3) using free Gemini function calling."""

    MAX_STEPS = 3

    def __init__(self, settings: Settings, provider: VisionProvider | None = None):
        self.settings = settings
        self._provider = provider

    def _get_provider(self) -> VisionProvider:
        return self._provider if self._provider is not None else build_vision_provider(self.settings)

    async def _execute_tool(
        self,
        tool_name: str,
        args: dict[str, Any],
        image: PreparedImage,
        language: SupportedLanguage,
        provider: VisionProvider,
    ) -> tuple[dict[str, Any], str]:
        if tool_name == "check_image_quality":
            quality = analyze_image_quality(image.jpeg_bytes)
            summary = f"quality={quality['quality_status']}, brightness={quality['brightness_mean_0_255']}, sharpness={quality['edge_sharpness']}"
            return quality, summary

        if tool_name == "read_visible_text":
            res = await provider.read_text(image, language)
            return {"extracted_text": res.text}, f"Extracted {len(res.text)} chars of text"

        if tool_name == "detect_objects_layout":
            res = await provider.identify_objects_json(image, language)
            return {"objects_json": res.text}, "Identified objects and spatial layout"

        if tool_name == "identify_indian_currency":
            res = await provider.identify_currency_json(image, language)
            return {"currency_json": res.text}, "Checked Indian currency note"

        if tool_name == "summarize_for_speech":
            source_text = str(args.get("text") or "").strip()
            if not source_text:
                return {"error": "No text supplied to summarize."}, "Skipped empty summary"
            res = await provider.summarize_text(source_text, language)
            return {"summary": res.text}, "Summarized text for speech"

        return {"error": f"Unknown tool '{tool_name}'."}, f"Unknown tool {tool_name}"

    async def assist(
        self,
        image: PreparedImage,
        goal: str,
        language: SupportedLanguage,
    ) -> AgentAssistResponse:
        provider = self._get_provider()
        start_total = time.perf_counter()

        if isinstance(provider, GeminiVisionProvider):
            final_answer, steps = await self._run_gemini_agent_loop(
                provider=provider,
                image=image,
                goal=goal,
                language=language,
            )
        else:
            final_answer, steps = await self._run_fallback_agent(
                provider=provider,
                image=image,
                goal=goal,
                language=language,
            )

        return AgentAssistResponse(
            goal=goal,
            final_answer=final_answer,
            agent_steps=steps,
            language=language,
            provider=provider.provider_name,
            model=provider.model_name,
            latency_ms=_elapsed_ms(start_total),
            image_meta=image.meta,
        )

    async def _run_gemini_agent_loop(
        self,
        provider: GeminiVisionProvider,
        image: PreparedImage,
        goal: str,
        language: SupportedLanguage,
    ) -> tuple[str, list[AgentStep]]:
        client, types = provider._build_client_and_types()
        tool_config = _tool_declarations(types)
        system_prompt = prompts.build_agent_system_prompt(goal, language)

        contents: list[Any] = [
            types.Content(
                role="user",
                parts=[
                    types.Part.from_text(text=system_prompt),
                    types.Part.from_bytes(data=image.jpeg_bytes, mime_type="image/jpeg"),
                ],
            )
        ]

        steps: list[AgentStep] = []
        last_tool_outputs: dict[str, Any] = {}

        for _ in range(self.MAX_STEPS):
            try:
                response = await asyncio.to_thread(
                    client.models.generate_content,
                    model=provider.model_name,
                    contents=contents,
                    config=types.GenerateContentConfig(
                        tools=[tool_config],
                        temperature=0.2,
                        max_output_tokens=650,
                    ),
                )
            except Exception as exc:
                raise GeminiVisionProvider._map_exception(exc) from exc

            function_calls = getattr(response, "function_calls", None) or []
            if not function_calls:
                final_text = (getattr(response, "text", None) or "").strip()
                if final_text:
                    return final_text, steps
                break

            candidates = getattr(response, "candidates", None) or []
            if candidates and getattr(candidates[0], "content", None) is not None:
                contents.append(candidates[0].content)

            response_parts: list[Any] = []
            for fc in function_calls:
                tool_name = str(getattr(fc, "name", "") or "")
                raw_args = getattr(fc, "args", None) or {}
                args = dict(raw_args) if isinstance(raw_args, dict) else {}

                t_start = time.perf_counter()
                tool_result, step_summary = await self._execute_tool(
                    tool_name=tool_name,
                    args=args,
                    image=image,
                    language=language,
                    provider=provider,
                )
                last_tool_outputs[tool_name] = tool_result
                steps.append(
                    AgentStep(
                        step_number=len(steps) + 1,
                        tool_name=tool_name,
                        summary=step_summary,
                        duration_ms=_elapsed_ms(t_start),
                    )
                )
                response_parts.append(
                    types.Part.from_function_response(
                        name=tool_name,
                        response=tool_result,
                    )
                )

            contents.append(types.Content(role="user", parts=response_parts))

        # Final synthesis call if MAX_STEPS finished on tool responses without final text.
        try:
            synthesis = await asyncio.to_thread(
                client.models.generate_content,
                model=provider.model_name,
                contents=contents + [
                    types.Content(
                        role="user",
                        parts=[
                            types.Part.from_text(
                                text="Now provide the final concise spoken answer for the user based on your tool outputs."
                            )
                        ],
                    )
                ],
                config=types.GenerateContentConfig(temperature=0.2, max_output_tokens=500),
            )
            final_text = (getattr(synthesis, "text", None) or "").strip()
            if final_text:
                return final_text, steps
        except Exception:
            pass

        if last_tool_outputs:
            return json.dumps(last_tool_outputs, ensure_ascii=False), steps
        raise AiServiceError(
            detail="Smart Agent could not complete analysis. Please try another photo.",
            error_code="AGENT_EMPTY_RESPONSE",
            status_code=502,
        )

    async def _run_fallback_agent(
        self,
        provider: VisionProvider,
        image: PreparedImage,
        goal: str,
        language: SupportedLanguage,
    ) -> tuple[str, list[AgentStep]]:
        """Deterministic 2-step quality + goal-routed agent for non-Gemini providers / mocks."""
        steps: list[AgentStep] = []

        t0 = time.perf_counter()
        quality = analyze_image_quality(image.jpeg_bytes)
        steps.append(
            AgentStep(
                step_number=1,
                tool_name="check_image_quality",
                summary=f"quality={quality['quality_status']}, brightness={quality['brightness_mean_0_255']}",
                duration_ms=_elapsed_ms(t0),
            )
        )

        lower_goal = goal.lower()
        t1 = time.perf_counter()
        if any(k in lower_goal for k in ("rupee", "currency", "note", "money", "₹", "रुप", "नोट")):
            res = await provider.identify_currency_json(image, language)
            steps.append(
                AgentStep(
                    step_number=2,
                    tool_name="identify_indian_currency",
                    summary="Checked Indian currency note",
                    duration_ms=_elapsed_ms(t1),
                )
            )
            answer = res.text
        elif any(k in lower_goal for k in ("read", "text", "label", "medicine", "notice", "पढ़", "वाचा")):
            res = await provider.read_text(image, language)
            steps.append(
                AgentStep(
                    step_number=2,
                    tool_name="read_visible_text",
                    summary=f"Extracted {len(res.text)} chars of text",
                    duration_ms=_elapsed_ms(t1),
                )
            )
            answer = res.text
        else:
            res = await provider.describe_scene(image, language)
            steps.append(
                AgentStep(
                    step_number=2,
                    tool_name="detect_objects_layout",
                    summary="Analyzed scene and layout",
                    duration_ms=_elapsed_ms(t1),
                )
            )
            answer = res.text

        if quality["quality_status"] != "good":
            answer = f"{quality['advice']} {answer}"
        return answer, steps
