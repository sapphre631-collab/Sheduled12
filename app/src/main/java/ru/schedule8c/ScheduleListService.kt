package ru.schedule8c

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class ScheduleListService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsService.RemoteViewsFactory =
        ListFactory(applicationContext)
}

private class ListFactory(private val ctx: Context) : RemoteViewsService.RemoteViewsFactory {
    private var items: List<Lesson> = emptyList()
    private var gray = false

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val st = widgetState(ctx)
        items = st.list
        gray = st.listGray
    }

    override fun onDestroy() {}

    override fun getCount() = items.size

    override fun getViewAt(pos: Int): RemoteViews {
        val l = items[pos]
        val (emoji, _) = styleFor(l)
        val rv = RemoteViews(ctx.packageName, R.layout.item_lesson)
        rv.setTextViewText(R.id.tvItemTitle, "$emoji ${l.subj}")
        val room = if (l.room.isNotEmpty()) " · каб. ${l.room}" else ""
        rv.setTextViewText(R.id.tvItemSub, "${fmt(l.s)} – ${fmt(l.e)}$room")
        rv.setTextColor(R.id.tvItemTitle, if (gray) Color.LTGRAY else Color.WHITE)
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 1
    override fun getItemId(pos: Int) = pos.toLong()
    override fun hasStableIds() = true
}
