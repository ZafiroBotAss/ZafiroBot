package com.dremarc.zafiro.data.welcome

import com.dremarc.zafiro.domain.welcome.FixedAnswer
import com.dremarc.zafiro.domain.welcome.WelcomeAnswers
import com.dremarc.zafiro.domain.welcome.WelcomeState

/** Decisión pura del chat: ¿esta frase se contesta con una respuesta fija, sin llamar a ninguna IA? */
object WelcomeChat {
    fun fixedAnswer(text: String, hasAttachments: Boolean, state: WelcomeState?): FixedAnswer? =
        if (hasAttachments || state == null) null else WelcomeAnswers.answer(text, state)
}
