package com.example.spendly.subscriptions

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.spendly.MainActivity
import com.example.spendly.R
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import java.time.LocalDate

/**
 * Subscription reminders: their channel, the notifications and the short confirmations a button
 * leaves. Names and amounts stay off the lock screen.
 */
object SubscriptionNotifier {
    const val EXTRA_SUBSCRIPTION_ID = "com.example.spendly.SUBSCRIPTION_ID"
    private const val CHANNEL_ID = "subscription_reminders"

    // Reminders and bank alerts replace each other per plan; add asks have their own tag so a
    // heads-up can't replace one, and confirmations theirs so tidying up doesn't remove them
    const val TAG = "subscription"
    const val TAG_ADD = "subscription_add"
    private const val TAG_DONE = "subscription_done"

    /** Whether a reminder would show: the Android 13+ permission, the app's switch and the channel's. */
    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        return manager.getNotificationChannelCompat(CHANNEL_ID)?.importance != NotificationManagerCompat.IMPORTANCE_NONE
    }

    /** Android 13+ asks separately, the first time a plan is saved. */
    fun needsPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    private fun channel(context: Context): NotificationManagerCompat = NotificationManagerCompat.from(context).apply {
        createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("Subscription reminders")
                .setDescription("Before a subscription renews or a free trial ends, and when a renewal can be added")
                .build()
        )
    }

    private fun base(context: Context, planId: Long, text: NoticeText) =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_spendly)
            .setContentTitle(text.title)
            .setContentText(text.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openPlan(context, planId))
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_spendly)
                    .setContentTitle("Subscription reminder")
                    .build()
            )

    // Its data keeps it apart from SMS expense intents (no data) and widget ones (spendly://widget/…)
    private fun openPlan(context: Context, planId: Long): PendingIntent = PendingIntent.getActivity(
        context,
        planId.toInt(),
        Intent(context, MainActivity::class.java)
            .setData(Uri.parse("spendly://subscription/$planId"))
            .putExtra(EXTRA_SUBSCRIPTION_ID, planId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun action(context: Context, planId: Long, action: NoticeAction, charge: LocalDate): NotificationCompat.Action {
        val intent = Intent(context, SubscriptionActionReceiver::class.java)
            .setData(Uri.parse("spendly://subscription/$planId/${action.name}/$charge"))
        val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Action.Builder(0, actionLabel(action), pending).build()
    }

    /** Posts [notice] for [plan]; does nothing when notifications can't show. */
    fun post(context: Context, plan: Subscription, notice: Notice, today: LocalDate, fx: com.example.spendly.data.Fx) {
        if (!canPost(context)) return
        val builder = base(context, plan.id, noticeText(notice, plan, today, fx))
        noticeActions(notice.kind).forEach { builder.addAction(action(context, plan.id, it, notice.charge)) }
        val tag = if (notice.kind == NoticeKind.ADD) TAG_ADD else TAG
        channel(context).notify(tag, plan.id.toInt(), builder.build())
    }

    /** A bank's AutoPay notice named a plan being cancelled: buttons only while it isn't cancelled yet. */
    fun postBankAlert(context: Context, plan: Subscription, text: NoticeText, today: LocalDate) {
        if (!canPost(context)) return
        val builder = base(context, plan.id, text)
        if (plan.status != SubscriptionStatus.CANCELLED) {
            val charge = plan.nextCharge(today)
            builder.addAction(action(context, plan.id, NoticeAction.CANCELLED, charge))
            builder.addAction(action(context, plan.id, NoticeAction.KEEP, charge))
        }
        channel(context).notify(TAG, plan.id.toInt(), builder.build())
    }

    /** Replaces the notification a button was on with a short, silent confirmation for 4 seconds. */
    fun confirm(context: Context, tag: String, planId: Long, text: NoticeText) {
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(tag, planId.toInt())
        if (!canPost(context)) return
        val done = base(context, planId, text)
            .setSilent(true)
            .setTimeoutAfter(4_000)
            .build()
        channel(context).notify(TAG_DONE, planId.toInt(), done)
    }

    fun cancel(context: Context, tag: String, planId: Long) = NotificationManagerCompat.from(context).cancel(tag, planId.toInt())

    /**
     * Removes posted reminders for plans that are gone or cancelled (keeping a cancelled plan's
     * bank alert), and add asks whose renewal is recorded now: [stillWanted] says whether an add
     * ask for that plan still applies.
     */
    fun tidy(context: Context, plans: List<Subscription>, today: LocalDate, stillWanted: (Subscription) -> Boolean = { true }) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val byId = plans.associateBy { it.id.toInt() }
        runCatching { manager.activeNotifications }.getOrNull().orEmpty().forEach { posted ->
            val plan = byId[posted.id]
            val live = plan != null && plan.status != SubscriptionStatus.CANCELLED
            val stale = when (posted.tag) {
                TAG -> !live && !(plan != null && plan.recentBankNotice(today))
                TAG_ADD -> !live || !stillWanted(plan!!)
                else -> false
            }
            if (stale) manager.cancel(posted.tag, posted.id)
        }
    }
}
