package com.markin.tirgum

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Sends the journal file to another app (Telegram, mail): Igor sends it for review. */
private fun android.content.Context.shareJournal() {
    val file = Tirgum.get(this).journal.file
    if (!file.isFile) return
    val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.journal", file)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_STREAM, uri)
        .putExtra(android.content.Intent.EXTRA_SUBJECT, "Журнал Tirgum")
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(android.content.Intent.createChooser(send, "Журнал переводов").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** One screen: the models, a test of the translation, the dictionary. Forkgram uses the service, not this screen. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = Tirgum.get(this)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { Screen(app) }
            }
        }
    }
}

/** Choices of cores on the screen, and the order of the speed test. */
private val CORES = listOf(1, 2, 4, 6)

/** The speed test's text: a news item of 07.12 from Igor's channel. */
private const val SPEED_SAMPLE = "איזנקוט בשיחות סגורות: אחליף את ראש השב״כ זיני ואת ראש המוסד גופמן\n\nלפי דיווח של מיכאל שמש, בשיחות שניהל בימים האחרונים אמר יו\"ר ישר גדי איזנקוט שאחרי הקמת הממשלה הוא יפעל להדחת ראש השב\"כ דוד זיני וראש המוסד רומן גופמן, שמונו ע\"י נתניהו."

private fun mb(bytes: Long) = "%.1f МБ".format(bytes / 1_000_000.0)

@Composable
private fun Screen(app: Tirgum) {
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Tirgum — переводчик для Forkgram", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Без сети, на движке Firefox. Иврит и английский → русский. В Forkgram: Настройки → Язык → " +
                "Translation Engine → Offline Translator.",
            style = MaterialTheme.typography.bodyMedium,
        )

        // ---- Forkgram ----
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Запросы от Forkgram", fontWeight = FontWeight.SemiBold)
                var last by remember { mutableStateOf(app.stats.last()) }
                LaunchedEffect(Unit) { while (true) { last = app.stats.last(); delay(2000) } }
                var signature by remember { mutableStateOf(app.signature) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Подпись «— Tirgum ${app.version} · офлайн» в конце перевода", Modifier.weight(1f))
                    Switch(signature, { signature = it; app.signature = it })
                }
                if (last.count == 0) Text("Пока ни одного: Forkgram сюда не обращался.")
                else {
                    val time = SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault()).format(Date(last.at))
                    Text("Переводов: ${last.count}. Последний: $time, ${last.chars} знаков, ${last.ms} мс.")
                    last.error?.let { Text("⚠️ Ошибка: $it", color = MaterialTheme.colorScheme.error) }
                }
                var journaling by remember { mutableStateOf(app.journaling) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Журнал переводов: иврит, английский и перевод, последние ${Journal.KEEP}, только на телефоне", Modifier.weight(1f))
                    Switch(journaling, { journaling = it; app.journaling = it })
                }
                var entries by remember { mutableIntStateOf(app.journal.count()) }
                LaunchedEffect(last.count) { entries = withContext(Dispatchers.IO) { app.journal.count() } }
                Text("В журнале: $entries", style = MaterialTheme.typography.bodySmall)
                if (entries > 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    Button(onClick = { context.shareJournal() }) { Text("Поделиться журналом") }
                    OutlinedButton(onClick = { app.journal.clear(); entries = 0 }) { Text("Очистить") }
                }
            }
        }

        // ---- Models ----
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Модели", fontWeight = FontWeight.SemiBold)
                Text(
                    "Большая модель иврита: OPUS-MT, Helsinki-NLP, лицензия CC-BY 4.0.",
                    style = MaterialTheme.typography.bodySmall,
                )
                for (p in Packs.ALL) {
                    var progress by remember { mutableStateOf<Float?>(null) }
                    var error by remember { mutableStateOf<String?>(null) }
                    val ready = remember(refresh) { app.store.isReady(p) }
                    Column {
                        Text("${p.label}, версия ${p.version}, ${mb(p.size)}")
                        Text(if (ready) "✅ Скачана, проверена" else "⬇️ Не скачана", style = MaterialTheme.typography.bodySmall)
                        error?.let { Text("⚠️ $it", color = MaterialTheme.colorScheme.error) }
                        val pr = progress
                        if (pr != null) {
                            LinearProgressIndicator(progress = { pr }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                        } else if (!ready) {
                            Button(onClick = {
                                error = null
                                progress = 0f
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            app.store.download(p) { done, all -> progress = done.toFloat() / all }
                                        }
                                    } catch (e: Exception) {
                                        error = e.message ?: e.toString()
                                    }
                                    progress = null
                                    refresh++
                                }
                            }) { Text("Скачать") }
                        }
                    }
                }
            }
        }

        // ---- Hebrew model switch (Igor 08.12) ----
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                var big by remember { mutableStateOf(app.bigHebrew) }
                val bigReady = remember(refresh) { app.store.isReady(Packs.HEEN_BIG) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Иврит → английский: большая модель OPUS-MT", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Switch(big, { big = it; app.bigHebrew = it })
                }
                Text(
                    "Точнее в заголовках и редких словах, но в несколько раз медленнее. Выключено: маленькая модель Mozilla.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    when {
                        !big -> "Сейчас переводит: маленькая (Mozilla tiny)"
                        bigReady -> "Сейчас переводит: большая (OPUS-MT)"
                        else -> "⚠️ Большая модель не скачана: пока переводит маленькая. Скачай её выше."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                var threads by remember { mutableIntStateOf(app.threads) }
                Text("Ядер на перевод", Modifier.padding(top = 8.dp), fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (n in CORES) {
                        if (n == threads) Button(onClick = {}) { Text("$n") }
                        else OutlinedButton(onClick = { threads = n; app.threads = n }) { Text("$n") }
                    }
                }
                Text(
                    "1 — как движок Firefox, на одном ядре. Больше ядер: быстрее, но телефон греется сильнее.",
                    style = MaterialTheme.typography.bodySmall,
                )
                var speed by remember { mutableStateOf("") }
                var measuring by remember { mutableStateOf(false) }
                OutlinedButton(enabled = !measuring, onClick = {
                    measuring = true
                    speed = ""
                    scope.launch {
                        speed = withContext(Dispatchers.IO) {
                            try {
                                val model = if (app.hebrewModel() == "big") "большая" else "маленькая"
                                val res = app.engine.measure(SPEED_SAMPLE, CORES, app.threads)
                                val one = res.first().second.coerceAtLeast(1)
                                "Новость ${SPEED_SAMPLE.length} знаков, иврит → русский, модель иврита $model:\n" +
                                    res.joinToString("\n") { (n, ms) ->
                                        "ядер $n: $ms мс" + if (n > 1) " (в %.1f раза быстрее)".format(one.toDouble() / ms) else ""
                                    }
                            } catch (e: Engine.Unavailable) {
                                "⚠️ Сначала скачай модели выше."
                            } catch (e: Throwable) {
                                "⚠️ ${e.message ?: e}"
                            }
                        }
                        measuring = false
                    }
                }) { Text(if (measuring) "Замеряю…" else "Проверить скорость") }
                if (speed.isNotEmpty()) SelectionContainer { Text(speed, style = MaterialTheme.typography.bodySmall) }
            }
        }

        // ---- Test ----
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Проверить перевод", fontWeight = FontWeight.SemiBold)
                var input by remember { mutableStateOf("ראש השב״כ דוד זיני") }
                var output by remember { mutableStateOf("") }
                var busy by remember { mutableStateOf(false) }
                OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth().heightIn(min = 96.dp), label = { Text("Текст") })
                Button(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        output = withContext(Dispatchers.IO) {
                            val t0 = System.nanoTime()
                            try {
                                val out = app.engine.translate(input, null, "ru")
                                "$out\n\n(${(System.nanoTime() - t0) / 1_000_000} мс)"
                            } catch (e: Engine.Unavailable) {
                                "⚠️ Сначала скачай модели выше."
                            } catch (e: Throwable) {
                                "⚠️ ${e.message ?: e}"
                            }
                        }
                        busy = false
                    }
                }) { Text(if (busy) "Перевожу…" else "Перевести") }
                if (output.isNotEmpty()) SelectionContainer { Text(output) }
            }
        }

        // ---- Dictionary ----
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Словарь правок", fontWeight = FontWeight.SemiBold)
                Text(
                    "Твои правки идут первыми, потом встроенные (${Glossary.BUILT_IN.size}: ШАБАК, «сместить», имена…).",
                    style = MaterialTheme.typography.bodySmall,
                )
                var text by remember {
                    mutableStateOf(if (app.glossaryFile.isFile) app.glossaryFile.readText() else Glossary.EXAMPLE)
                }
                var status by remember { mutableStateOf("") }
                OutlinedTextField(text, { text = it; status = "" }, Modifier.fillMaxWidth().heightIn(min = 200.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val (rules, errors) = Glossary.parse(text)
                        app.glossaryFile.writeText(text)
                        status = if (errors.isEmpty()) "✅ Сохранено, правил: ${rules.size}"
                        else "⚠️ Сохранено, но не понял строки:\n" + errors.joinToString("\n")
                    }) { Text("Сохранить") }
                    OutlinedButton(onClick = { text = Glossary.EXAMPLE; status = "" }) { Text("Образец") }
                }
                if (status.isNotEmpty()) Text(status)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
