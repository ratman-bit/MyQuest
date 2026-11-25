package com.myquest.protocol.profile

import com.myquest.protocol.proto.BuildInfoResponse

enum class QuestModel(val displayName: String, val imageKey: String) {
    Quest1("Meta Quest", "quest1"),
    Quest2("Meta Quest 2", "quest2"),
    QuestPro("Meta Quest Pro", "quest_pro"),
    Quest3("Meta Quest 3", "quest3"),
    Quest3S("Meta Quest 3S", "quest3s"),
    Unknown("Quest headset", "quest_generic");

    companion object {
        fun identify(buildInfo: BuildInfoResponse?): QuestModel {
            val haystack = listOfNotNull(
                buildInfo?.product,
                buildInfo?.device,
                buildInfo?.model,
                buildInfo?.fingerprint,
                buildInfo?.board,
            ).joinToString(" ").lowercase()
            return when {
                haystack.contains("panther") -> Quest3S
                haystack.contains("eureka") -> Quest3
                haystack.contains("seacliff") -> QuestPro
                haystack.contains("hollywood") -> Quest2
                haystack.contains("monterey") || haystack.contains("pacific") -> Quest1
                haystack.contains("quest 3s") -> Quest3S
                haystack.contains("quest 3") -> Quest3
                haystack.contains("quest pro") -> QuestPro
                haystack.contains("quest 2") -> Quest2
                haystack.contains("quest") -> Quest1
                else -> Unknown
            }
        }

        fun identifyByName(name: String?): QuestModel {
            val n = name?.lowercase() ?: return Unknown
            return when {
                n.contains("3s") -> Quest3S
                n.contains("quest 3") || n.contains("quest3") -> Quest3
                n.contains("pro") -> QuestPro
                n.contains("quest 2") || n.contains("quest2") -> Quest2
                n.contains("quest") || n.contains("oculus") -> Quest1
                else -> Unknown
            }
        }
    }
}
