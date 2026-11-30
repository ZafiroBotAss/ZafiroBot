package com.dremarc.grokbot.data.claudecode

/** Herramientas de los conectores de claude.ai. Solo [read] está permitido. */
internal object GoogleTools {
    private const val PREFIX = "mcp__claude_ai_"

    val read: List<String> =
        tools("Gmail", "search_threads", "get_thread", "get_message", "list_labels", "list_drafts", "get_draft") +
            tools("Google_Calendar", "list_calendars", "list_events", "get_event", "search_events", "suggest_time") +
            tools("Google_Drive", "search_files", "list_recent_files", "read_file_content", "get_file_metadata")

    /** Se retiran del modelo: escrituras de Google y los demás conectores conocidos. */
    val blocked: List<String> =
        tools(
            "Gmail", "send_message", "reply", "forward", "create_draft", "update_draft", "delete_draft",
            "trash_message", "trash_thread", "untrash_message", "untrash_thread", "create_label",
            "update_label", "delete_label", "label_message", "label_thread", "unlabel_message",
            "unlabel_thread", "update_message_labels", "mark_message_spam", "mark_thread_spam",
            "unmark_message_spam", "unmark_thread_spam", "apply_sensitive_message_label",
            "apply_sensitive_thread_label", "download_gmail_attachment",
        ) +
            tools("Google_Calendar", "create_event", "update_event", "delete_event", "respond_to_event") +
            tools(
                "Google_Drive", "create_file", "update_file", "copy_file", "trash_file", "share_file",
                "request_access", "download_file_content",
            ) +
            listOf(
                "Canva", "Claude_Docs", "github", "Google_Docs", "Google_Slides", "Lovable", "Netlify",
                "Notion", "Shopify", "Vercel", "Xtarify",
            ).map { PREFIX + it }

    private fun tools(server: String, vararg names: String) = names.map { "$PREFIX${server}__$it" }
}
