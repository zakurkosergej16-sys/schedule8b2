package com.example.schoolwidget

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import android.widget.Toast
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Calendar

data class Lesson(
    val number: Int,
    val subject: String,
    val teacher: String,
    val start: LocalTime,
    val end: LocalTime
)

data class WidgetState(
    val dayName: String,
    val statusText: String,
    val isLessonNow: Boolean,
    val currentTitle: String,
    val currentSubtitle: String,
    val nextTitle: String,
    val progressPercent: Int,
    val countdownText: String
)

object ScheduleData {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    private val bells = mapOf(
        1 to Pair(LocalTime.of(8, 30), LocalTime.of(9, 10)),
        2 to Pair(LocalTime.of(9, 20), LocalTime.of(10, 0)),
        3 to Pair(LocalTime.of(10, 20), LocalTime.of(11, 0)),
        4 to Pair(LocalTime.of(11, 20), LocalTime.of(12, 0)),
        5 to Pair(LocalTime.of(12, 10), LocalTime.of(12, 50)),
        6 to Pair(LocalTime.of(13, 0), LocalTime.of(13, 40)),
        7 to Pair(LocalTime.of(13, 50), LocalTime.of(14, 30))
    )

    private val rawSchedule: Map<Int, List<Pair<String, String>>> = mapOf(
        1 to listOf(
            "Разговоры о важном" to "",
            "Информатика" to "Информатик2",
            "Труд (технология)" to "Михайлов П.А., Гр. 1, Янгулова Н.В.",
            "Английский язык" to "Пономарёва Е.Б. (Гр.1), Цкахая М.А.",
            "Геометрия" to "Хрипунова Е.А.",
            "Русский язык" to "Кузьменко Н.М.",
            "ОБиЗР" to "Лазарев А.Н."
        ),
        2 to listOf(
            "История" to "Алейников О.А.",
            "Химия" to "Ермоленко Л.В.",
            "Биология" to "Доронина Л.А.",
            "Теория вер. и стат." to "Хрипунова Е.А.",
            "Литература" to "Кузьменко Н.М.",
            "Алгебра" to "Хрипунова Е.А."
        ),
        3 to listOf(
            "Физика" to "Стародубцева И.А.",
            "Геометрия" to "Хрипунова Е.А.",
            "География" to "Сластухина Е.А.",
            "Алгебра" to "Хрипунова Е.А.",
            "Английский язык" to "Пономарёва Е.Б. (Гр.1), Цкахая М.А. (Гр.2)",
            "История" to "Алейников О.А.",
            "Русский язык" to "Кузьменко Н.М."
        ),
        4 to listOf(
            "Литература" to "Кузьменко Н.М.",
            "Алгебра" to "Хрипунова Е.А.",
            "Физика" to "Стародубцева И.А.",
            "Биология" to "Доронина Л.А.",
            "Английский язык" to "Пономарёва Е.Б. (Гр.1), Цкахая М.А. (Гр.2)",
            "Физкультура" to "Шутько М.Н.",
            "Алгебра" to "Хрипунова Е.А."
        ),
        5 to listOf(
            "Химия" to "Ермоленко Л.В.",
            "История" to "Алейников О.А.",
            "Физкультура" to "Шутько М.Н.",
            "Музыка" to "Виноградова И.И.",
            "Русский язык" to "Кузьменко Н.М.",
            "География" to "Сластухина Е.А.",
            "Литература" to "Кузьменко Н.М."
        )
    )

    private fun getLessonsForDay(dayOfWeek: Int): List<Lesson> {
        val list = rawSchedule[dayOfWeek] ?: return emptyList()
        return list.mapIndexed { index, pair ->
            val num = index + 1
            val (start, end) = bells[num]!!
            Lesson(num, pair.first, pair.second, start, end)
        }
    }

    fun calculateState(now: LocalDateTime = LocalDateTime.now()): WidgetState {
        val dayOfWeek = now.dayOfWeek.value
        val dayName = when (dayOfWeek) {
            DayOfWeek.MONDAY.value -> "Понедельник"
            DayOfWeek.TUESDAY.value -> "Вторник"
            DayOfWeek.WEDNESDAY.value -> "Среда"
            DayOfWeek.THURSDAY.value -> "Четверг"
            DayOfWeek.FRIDAY.value -> "Пятница"
            DayOfWeek.SATURDAY.value -> "Суббота"
            else -> "Воскресенье"
        }

        if (dayOfWeek > 5) {
            val mondayFirst = getLessonsForDay(1).firstOrNull()
            return WidgetState(
                dayName = dayName,
                statusText = "ВЫХОДНОЙ",
                isLessonNow = false,
                currentTitle = "Отдыхаем!",
                currentSubtitle = "Занятия в понедельник",
                nextTitle = mondayFirst?.let {
                    "Пн, 1 урок: ${it.subject} (${it.start.format(timeFormatter)})"
                } ?: "",
                progressPercent = 0,
                countdownText = ""
            )
        }

        val lessons = getLessonsForDay(dayOfWeek)
        val currentTime = now.toLocalTime()

        val currentLesson = lessons.firstOrNull { !currentTime.isBefore(it.start) && currentTime.isBefore(it.end) }
        val nextLesson = lessons.firstOrNull { currentTime.isBefore(it.start) }

        if (currentLesson != null) {
            val totalSeconds = Duration.between(currentLesson.start, currentLesson.end).seconds
            val elapsedSeconds = Duration.between(currentLesson.start, currentTime).seconds
            val remainingSeconds = totalSeconds - elapsedSeconds
            val progress = ((elapsedSeconds.toDouble() / totalSeconds) * 100).toInt().coerceIn(0, 100)

            val nextInDay = lessons.firstOrNull { it.number == currentLesson.number + 1 }
            val nextStr = if (nextInDay != null) {
                "Следующий: №${nextInDay.number} ${nextInDay.subject} • ${nextInDay.start.format(timeFormatter)} (${nextInDay.teacher})"
            } else {
                "Следующий: уроков больше нет"
            }

            return WidgetState(
                dayName = dayName,
                statusText = "ИДЁТ УРОК №${currentLesson.number}",
                isLessonNow = true,
                currentTitle = currentLesson.subject,
                currentSubtitle = currentLesson.teacher,
                nextTitle = nextStr,
                progressPercent = progress,
                countdownText = "До звонка: ${formatDuration(remainingSeconds)}"
            )
        }

        if (nextLesson != null && lessons.firstOrNull() == nextLesson) {
            val remainingSeconds = Duration.between(currentTime, nextLesson.start).seconds
            return WidgetState(
                dayName = dayName,
                statusText = "СКОРО НАЧАЛО",
                isLessonNow = false,
                currentTitle = "1 урок: ${nextLesson.subject}",
                currentSubtitle = nextLesson.teacher,
                nextTitle = "Начало в ${nextLesson.start.format(timeFormatter)}",
                progressPercent = 0,
                countdownText = "До звонка: ${formatDuration(remainingSeconds)}"
            )
        }

        if (nextLesson != null) {
            val remainingSeconds = Duration.between(currentTime, nextLesson.start).seconds
            return WidgetState(
                dayName = dayName,
                statusText = "ПЕРЕМЕНА",
                isLessonNow = false,
                currentTitle = "Следующий: №${nextLesson.number} ${nextLesson.subject}",
                currentSubtitle = nextLesson.teacher,
                nextTitle = "Звонок в ${nextLesson.start.format(timeFormatter)}",
                progressPercent = 100,
                countdownText = "До звонка: ${formatDuration(remainingSeconds)}"
            )
        }

        return WidgetState(
            dayName = dayName,
            statusText = "УРОКИ ЗАВЕРШЕНЫ",
            isLessonNow = false,
            currentTitle = "Можно домой!",
            currentSubtitle = "Хорошего отдыха",
            nextTitle = "Завтра новый день",
            progressPercent = 100,
            countdownText = ""
        )
    }

    private fun formatDuration(seconds: Long): String {
        val mins = (seconds / 60).coerceAtLeast(0)
        return if (mins >= 60) "${mins / 60} ч ${mins % 60} мин" else "$mins мин"
    }
}

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
        scheduleNextUpdate(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_UPDATE_WIDGET) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val ids = appWidgetManager.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, appWidgetManager, id)
            }
            scheduleNextUpdate(context)
        }
    }

    companion object {
        private const val ACTION_UPDATE_WIDGET = "com.example.schoolwidget.ACTION_UPDATE"

        fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val state = ScheduleData.calculateState()

            val views = RemoteViews(context.packageName, R.layout.widget_schedule).apply {
                setTextViewText(R.id.tvDay, "8б класс • ${state.dayName}")
                setTextViewText(R.id.tvStatus, state.statusText)
                setTextViewText(R.id.tvCurrentSubject, state.currentTitle)
                setTextViewText(R.id.tvCurrentTeacher, state.currentSubtitle)
                setProgressBar(R.id.progressLesson, 100, state.progressPercent, false)
                setTextViewText(R.id.tvCountdown, state.countdownText)
                setTextViewText(R.id.tvNextLesson, state.nextTitle)

                val clickIntent = Intent(context, MainActivity::class.java)
                val clickPI = PendingIntent.getActivity(
                    context, 1, clickIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.tvCurrentSubject, clickPI)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun scheduleNextUpdate(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, ScheduleWidgetProvider::class.java).apply {
                action = ACTION_UPDATE_WIDGET
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val calendar = Calendar.getInstance().apply {
                add(Calendar.MINUTE, 1)
                set(Calendar.SECOND, 0)
            }
            alarmManager.set(AlarmManager.RTC, calendar.timeInMillis, pendingIntent)
        }
    }
}

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }

        val title = TextView(this).apply {
            text = "Виджет «Расписание 8б класса»"
            textSize = 22f
            gravity = Gravity.CENTER
        }

        val hint = TextView(this).apply {
            text = "Нажмите кнопку ниже, чтобы закрепить виджет на рабочем столе.\nЕсли не сработает — долгое нажатие на рабочий стол → Виджеты → Расписание 8б."
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 48)
        }

        val button = Button(this).apply {
            text = "Добавить виджет на экран"
            setOnClickListener { pinWidget() }
        }

        layout.addView(title)
        layout.addView(hint)
        layout.addView(button)
        setContentView(layout)
    }

    private fun pinWidget() {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, ScheduleWidgetProvider::class.java)
        if (manager.isRequestPinAppWidgetSupported) {
            val successCallback = PendingIntent.getBroadcast(
                this, 0, Intent(this, ScheduleWidgetProvider::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            manager.requestPinAppWidget(provider, null, successCallback)
        } else {
            Toast.makeText(this, "Долгое нажатие на рабочий стол → Виджеты → Расписание 8б", Toast.LENGTH_LONG).show()
        }
    }
}
