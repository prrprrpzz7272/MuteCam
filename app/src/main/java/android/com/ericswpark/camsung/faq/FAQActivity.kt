package android.com.ericswpark.camsung.faq

import android.com.ericswpark.camsung.R
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity

/** "More info": how-to tips (always open) and the FAQ (tap a question to expand it). */
class FAQActivity : AppCompatActivity() {

    private val tips = listOf(
        FAQ(R.string.tip_tile_title, R.string.tip_tile_body),
        FAQ(R.string.tip_shortcut_title, R.string.tip_shortcut_body),
        FAQ(R.string.tip_restart_title, R.string.tip_restart_body),
    )

    private val faqList = listOf(
        FAQ(R.string.faq_activity_phone_mute_title, R.string.faq_activity_phone_mute_description),
        FAQ(R.string.faq_activity_samsung_update_title, R.string.faq_activity_samsung_update_description),
        FAQ(R.string.faq_activity_android_warning_title, R.string.faq_activity_android_warning_description),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_faq)
        findViewById<View>(R.id.faq_back).setOnClickListener { onBackPressedDispatcher.onBackPressed() }

        val container = findViewById<ViewGroup>(R.id.faq_container)
        val inflater = LayoutInflater.from(this)
        addSection(inflater, container, R.string.more_section_tips)
        tips.forEach { addItem(inflater, container, it, expandable = false) }
        addSection(inflater, container, R.string.more_section_faq)
        faqList.forEach { addItem(inflater, container, it, expandable = true) }
    }

    private fun addSection(inflater: LayoutInflater, parent: ViewGroup, @StringRes title: Int) {
        val v = inflater.inflate(R.layout.faq_section, parent, false) as TextView
        v.setText(title)
        parent.addView(v)
    }

    private fun addItem(inflater: LayoutInflater, parent: ViewGroup, item: FAQ, expandable: Boolean) {
        val card = inflater.inflate(R.layout.faq_item, parent, false)
        val body = card.findViewById<TextView>(R.id.faq_item_description)
        val title = card.findViewById<TextView>(R.id.faq_item_title)
        title.setText(item.title)
        body.setText(item.description)

        if (expandable) {
            body.visibility = View.GONE
            setChevron(title, open = false)
            card.isClickable = true
            card.isFocusable = true
            card.setOnClickListener {
                val open = body.visibility != View.VISIBLE
                body.visibility = if (open) View.VISIBLE else View.GONE
                setChevron(title, open)
            }
        }
        parent.addView(card)
    }

    private fun setChevron(title: TextView, open: Boolean) {
        val icon = if (open) R.drawable.ic_expand_less else R.drawable.ic_expand_more
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, icon, 0)
    }
}
