package com.elekeza.backend.testutil

import com.elekeza.backend.common.ai.*

/** An AI whose lesson and page reading a test decides. Keeps the lesson requests it got. */
class FakeAiClient(
    var page: (ByteArray) -> String? = { null },
    var write: (SimplifyTextRequest) -> LessonJSON = { LessonJSON() },
) : AiClient {
    val requests = mutableListOf<SimplifyTextRequest>()

    override fun simplifyText(request: SimplifyTextRequest): LessonJSON {
        requests += request
        return write(request)
    }

    override fun readImage(image: ByteArray, mediaType: String): String? = page(image)

    override fun simplifyImage(request: SimplifyImageRequest) = error("not used")
    override fun generateQuiz(request: GenerateQuizRequest) = error("not used")
    override fun adaptiveResponse(request: AdaptiveResponseRequest) = error("not used")
    override fun wrongAnswerFlow(request: WrongAnswerFlowRequest) = error("not used")
    override fun tutorChat(request: TutorChatRequest) = error("not used")
}
