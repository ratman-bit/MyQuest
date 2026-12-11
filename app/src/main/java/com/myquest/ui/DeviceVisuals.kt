package com.myquest.ui

import androidx.compose.ui.graphics.Color
import com.myquest.R
import com.myquest.protocol.profile.QuestModel

object DeviceVisuals {

    fun drawable(model: QuestModel): Int = when (model) {
        QuestModel.Quest1 -> R.drawable.headset_quest1
        QuestModel.Quest2 -> R.drawable.headset_quest2
        QuestModel.QuestPro -> R.drawable.headset_quest_pro
        QuestModel.Quest3 -> R.drawable.headset_quest3
        QuestModel.Quest3S -> R.drawable.headset_quest3s
        QuestModel.Unknown -> R.drawable.quest_headset
    }

    fun isPhoto(model: QuestModel): Boolean = model != QuestModel.Unknown

    fun accent(model: QuestModel): Color = when (model) {
        QuestModel.Quest3S -> Color(0xFF00BFA5)
        QuestModel.Quest3 -> Color(0xFF7C4DFF)
        QuestModel.QuestPro -> Color(0xFF26418F)
        QuestModel.Quest2 -> Color(0xFF5B8DEF)
        QuestModel.Quest1 -> Color(0xFF8E24AA)
        QuestModel.Unknown -> Color(0xFF6750A4)
    }

    fun accentContainer(model: QuestModel): Color = when (model) {
        QuestModel.Quest3S -> Color(0xFFCCF3EC)
        QuestModel.Quest3 -> Color(0xFFE7DEFF)
        QuestModel.QuestPro -> Color(0xFFD7E2FF)
        QuestModel.Quest2 -> Color(0xFFDCE8FF)
        QuestModel.Quest1 -> Color(0xFFF3DAFB)
        QuestModel.Unknown -> Color(0xFFE7DEFF)
    }
}
