package com.microintel.evl.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.microintel.evl.data.Word
import com.microintel.evl.ui.*

/** Apps offered when installed. Each package must also be listed under <queries> in the manifest. */
private val AI_APPS = listOf(
    "ChatGPT" to "com.openai.chatgpt",
    "Claude" to "com.anthropic.claude",
    "Gemini" to "com.google.android.apps.bard",
    "Copilot" to "com.microsoft.copilot",
    "Perplexity" to "ai.perplexity.app.android",
    "DeepSeek" to "com.deepseek.chat"
)

private fun teacherPrompt(words: List<Word>) = """
Act as an expert English vocabulary teacher and etymologist.

I want to learn the following word(s) completely, not just memorize their meanings.

Word(s): ${words.joinToString(", ") { it.word }}

For each word, explain:

1. Meaning: Simple meaning in easy English.
2. Etymology: Origin, root word and historical development.
3. Pronunciation: Phonetic spelling and syllable breakdown.
4. Parts of speech: Noun, verb, adjective, adverb, etc., with examples.
5. Word family: Related forms and their meanings.
6. Synonyms: Similar words and their subtle differences.
7. Antonyms: Opposite words with explanations.
8. Formal vs informal: How to use the word in professional and casual conversations.
9. Collocations: Common words and phrases used with it.
10. Daily-life examples: At least 5 realistic sentences from everyday situations.
11. Memory tricks: Easy ways to remember the word permanently.
12. Common mistakes: Incorrect usage, confusing words and how to avoid them.
13. Contextual usage: How the word changes meaning depending on the situation.
14. Conversation practice: Show how to naturally use it in a real conversation.

If I provide a group of words:

- Explain each word individually.
- Compare similar words and highlight their subtle differences.
- Explain when to use one word instead of another.
- Give examples that demonstrate their differences.
- Group them according to meaning and context.

Teaching style:

- Use simple English.
- Give practical, relatable examples.
- Explain the differences clearly rather than just listing synonyms.
- Don't skip important details.
- Avoid unnecessary repetition.
- Test my understanding with a few questions at the end.
""".trimIndent()

private fun shareIntent(text: String) = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

/** Sends the prompt to the app (pkg = null opens the system share sheet). The prompt is also copied, as a fallback. */
private fun sendToAi(ctx: Context, pkg: String?, text: String) {
    try {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("EVL prompt", text))
    } catch (_: Exception) { }
    try {
        if (pkg == null) { ctx.startActivity(Intent.createChooser(shareIntent(text), "Ask AI")); return }
        try {
            ctx.startActivity(shareIntent(text).setPackage(pkg))
        } catch (_: Exception) {
            // the app doesn't accept shared text: just open it, the prompt is on the clipboard
            ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(pkg)!!)
            Toasts.show("Prompt copied. Paste it in the chat", "success")
        }
    } catch (_: Exception) { Toasts.show("Couldn't open. Prompt copied", "error") }
}

@Composable
fun AskAiDialog(words: List<Word>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val installed = remember { AI_APPS.filter { ctx.packageManager.getLaunchIntentForPackage(it.second) != null } }
    fun pick(pkg: String?) { onClose(); sendToAi(ctx, pkg, teacherPrompt(words)) }
    AlertDialog(
        onDismissRequest = onClose, containerColor = C.surface,
        title = { T("Learn these ${words.size} words with AI", 18, bold = true) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                installed.forEach { (name, pkg) -> EvlButton(name, { pick(pkg) }, wide = true, icon = Ic.stars) }
                EvlButton("Other apps", { pick(null) }, wide = true, icon = Ic.share)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { T("Cancel", 16, color = C.muted) } }
    )
}
