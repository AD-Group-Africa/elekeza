package com.elekeza.backend.common.ai

interface AiClient {
    fun simplifyText(request: SimplifyTextRequest): LessonJSON
    fun simplifyImage(request: SimplifyImageRequest): LessonJSON
    fun generateQuiz(request: GenerateQuizRequest): QuizJSON
    fun adaptiveResponse(request: AdaptiveResponseRequest): AdaptiveResponseJSON
    fun wrongAnswerFlow(request: WrongAnswerFlowRequest): WrongAnswerFlowJSON
    fun tutorChat(request: TutorChatRequest): TutorChatResponse

    /** The text on one scanned page, empty for a blank page. Null when it could not be read. */
    fun readImage(image: ByteArray, mediaType: String): String? = null
}