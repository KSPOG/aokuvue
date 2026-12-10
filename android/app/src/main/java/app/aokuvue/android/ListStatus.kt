package app.aokuvue.android

enum class ListStatus(val label: String) {
    CURRENT("Watching / Reading"),
    PLANNING("Planning"),
    COMPLETED("Completed"),
    DROPPED("Dropped"),
    PAUSED("Paused"),
    REPEATING("Rewatching / Rereading");

    companion object {
        fun parse(value: String?): ListStatus? = values().firstOrNull { it.name == value }
    }
}
