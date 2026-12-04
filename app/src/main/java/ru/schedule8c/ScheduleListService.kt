package ru.schedule8c

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class ScheduleListService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsService.RemoteViewsFactory =
        ListFactory(applicationContext)
}

private class ListFactory(private val ctx: Context) : RemoteViewsService.RemoteViewsFactory {
    private var items: List<Lesson> = emptyList()
    private var gray = false
    private var nowMin = 0
    private var listIsTomorrow = false

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val st = widgetState(ctx)
        items = st.list
        gray = st.listGray
        nowMin = st.nowMin
        listIsTomorrow = st.listIsTomorrow
    }

    override fun onDestroy() {}

    override fun getCount() = items.size

    override fun getViewAt(pos: Int): RemoteViews {
        val l = items[pos]
        val (emoji, color) = styleFor(l)
        val rv = RemoteViews(ctx.packageName, R.layout.item_lesson)
        rv.setInt(R.id.itemRoot, "setBackgroundColor", Color.parseColor(if (gray) "#5a5a5a" else color))
        rv.setTextViewText(R.id.tvItemIcon, emoji)
        rv.setTextViewText(R.id.tvItemTitle, l.subj)
        rv.setTextViewText(R.id.tvItemSub, "${fmt(l.s)} – ${fmt(l.e)}")
        rv.setTextViewText(R.id.tvItemRoom, if (l.room.isNotEmpty()) "каб. ${l.room}" else "пересдача")
        if (listIsTomorrow) {
            rv.setViewVisibility(R.id.tvItemEta, View.GONE)
        } else {
            rv.setViewVisibility(R.id.tvItemEta, View.VISIBLE)
            rv.setTextViewText(R.id.tvItemEta, "через ${l.s - nowMin} мин")
        }
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 1
    override fun getItemId(pos: Int) = pos.toLong()
    override fun hasStableIds() = true
}
