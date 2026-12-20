package cn.edu.buaa.scp.ui

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.Fragment
import cn.edu.buaa.scp.R
import cn.edu.buaa.scp.ScpApp
import cn.edu.buaa.scp.net.CampusService
import cn.edu.buaa.scp.net.CampusService.*
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** 校园服务入口本身不请求个人数据。只有选定服务后才打开对应的校方页面。 */
class CampusFragment : Fragment(R.layout.fragment_body) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.findViewById<View>(R.id.swipe).isEnabled = false
        val body = view.findViewById<LinearLayout>(R.id.body)
        addService(body, "智慧场馆", "预约场地", R.drawable.campus_sports,
            R.color.campus_sky, R.color.campus_blue, listOf(BADMINTON, TABLE_TENNIS, SWIMMING, BILLIARDS, RESERVATIONS)) {
            open(COURT)
        }
        addService(body, "校医院", "门诊挂号", R.drawable.campus_hospital,
            R.color.campus_mint, R.color.campus_teal, listOf(CLAIMS, CHECKUP, GUIDE)) {
            open(CLINIC)
        }
        addService(body, "校车", "查询购票", R.drawable.campus_bus,
            R.color.campus_sand, R.color.campus_amber, listOf(FROM_SHAHE, FROM_XUEYUAN, BUS_ORDERS)) {
            open(TICKETS)
        }
        if (ScpApp.get(requireContext()).demoMode) {
            body.addView(Ui.text(body.context, "离线预览 · 登录通财航后可办理", 12f, R.color.text_secondary).apply {
                gravity = Gravity.CENTER
            }, Ui.rowParams(body.context, 4f))
        }
    }

    private fun addService(
        body: LinearLayout, title: String, action: String, art: Int, background: Int,
        accent: Int, links: List<CampusService>, onClick: () -> Unit,
    ) {
        val context = body.context
        val card = MaterialCardView(context).apply {
            radius = dp(20).toFloat()
            cardElevation = dp(1).toFloat()
            strokeWidth = 0
            setCardBackgroundColor(Ui.color(context, R.color.surface))
        }
        val column = Ui.column(context)
        val hero = Ui.row(context).apply {
            setBackgroundColor(Ui.color(context, background))
            minimumHeight = dp(132)
            foreground = Ui.selectableForeground(context)
            contentDescription = "$title，$action"
            isFocusable = true
            setOnClickListener { onClick() }
        }
        val text = Ui.column(context).apply {
            setPadding(dp(20), dp(16), 0, dp(16))
            addView(Ui.text(context, title, 22f, R.color.brand_navy, bold = true))
            val cta = Ui.text(context, action, 14f, accent, bold = true).apply {
                setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_campus_forward, 0)
                TextViewCompat.setCompoundDrawableTintList(this, Ui.tint(Ui.color(context, accent)))
                compoundDrawablePadding = dp(6)
            }
            addView(cta, Ui.lp(WRAP_CONTENT, top = 10f, context = context))
        }
        hero.addView(text, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        hero.addView(ImageView(context).apply {
            setImageResource(art)
            scaleType = ImageView.ScaleType.FIT_END
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(0, dp(124), 1.15f).apply { gravity = Gravity.BOTTOM })
        column.addView(hero)
        val maxWidth = resources.configuration.screenWidthDp - 32
        val textWidth = links.sumOf { it.title.length * 14 } * resources.configuration.fontScale
        val rows = when {
            textWidth + links.size * 14 <= maxWidth -> listOf(links)
            links.size > 3 -> links.chunked(3)
            else -> links.chunked(2)
        }
        for (items in rows) {
            val row = Ui.row(context)
            items.forEachIndexed { index, item ->
                if (index > 0) row.addView(View(context).apply {
                    setBackgroundResource(R.color.divider)
                }, LinearLayout.LayoutParams(dp(1), dp(14)))
                val link = Ui.text(context, item.title, 13.5f, R.color.text_primary, bold = true).apply {
                    gravity = Gravity.CENTER
                    minimumHeight = dp(56)
                    minimumWidth = dp(48)
                    foreground = Ui.selectableForeground(context)
                    isFocusable = true
                    setOnClickListener { open(item) }
                }
                row.addView(link, LinearLayout.LayoutParams(0, WRAP_CONTENT, item.title.length + 1f))
            }
            column.addView(row)
        }
        card.addView(column)
        body.addView(card, Ui.lp(bottom = 16f, context = context))
    }

    private fun dp(value: Int) = Ui.dp(requireContext(), value.toFloat())

    private fun open(service: CampusService) {
        if (ScpApp.get(requireContext()).demoMode) {
            val detail = when (service) {
                FROM_SHAHE -> "沙河 → 学院路"
                FROM_XUEYUAN -> "学院路 → 沙河"
                BUS_ORDERS -> "查看车票、乘车记录和订单状态"
                TICKETS -> "选择出发站、到达站和出行日期，查询班次和余票"
                RESERVATIONS -> "查看场地预约记录"
                COURT -> "按校区、场馆和项目筛选场地，选择预约时段"
                CLINIC -> "通过统一身份认证进入校医院，预约挂号、缴费或查看报告"
                CLAIMS -> "查看公费医疗报销流程和报销记录"
                CHECKUP -> "选择职工体检安排，查看体检报告"
                GUIDE -> "查看校医院就诊须知和挂号缴费流程"
                else -> "查看${service.title}场地、收费标准和可订时段"
            }
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(service.title)
                .setMessage("$detail\n\n当前为离线预览。登录通财航后可进入学校系统办理。")
                .setPositiveButton("知道了", null).show()
        } else {
            startActivity(CampusWebActivity.intent(requireContext(), service))
        }
    }
}
