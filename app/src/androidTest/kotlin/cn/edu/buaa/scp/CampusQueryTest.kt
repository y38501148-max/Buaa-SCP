package cn.edu.buaa.scp

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import cn.edu.buaa.scp.net.CampusNavigation
import cn.edu.buaa.scp.net.CampusService
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 用本地表单验证站点切换与只读查询，不接触真实订单。 */
@RunWith(AndroidJUnit4::class)
class CampusQueryTest {
    @Test fun bothDirectionsOnlyRunQueryAndIgnoreChangedForm() {
        val page = "https://zhihuixiaoche.buaa.edu.cn/wechat/indexPage"
        val html = """
            <meta charset="UTF-8">
            <div id="start_station"><input value="沙河"></div>
            <div id="end_station"><input value="学院路"></div>
            <div id="select_station"><i onclick="let a=start_station.firstChild,b=end_station.firstChild;
                [a.value,b.value]=[b.value,a.value]"></i></div>
            <div id="shift_search" onclick="queries.push(start_station.firstChild.value)">查询</div>
            <script>window.queries=[];</script>
        """.trimIndent()
        ActivityScenario.launch(FollowUpTestActivity::class.java).use { scenario ->
            val done = CountDownLatch(1)
            var results = ""
            scenario.onActivity { activity ->
                val web = WebView(activity)
                web.settings.javaScriptEnabled = true
                web.settings.blockNetworkLoads = true
                activity.frame.addView(web)
                val outbound = CampusNavigation(CampusService.FROM_SHAHE).queryScript(page)
                val inbound = CampusNavigation(CampusService.FROM_XUEYUAN).queryScript(page)
                web.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        view.evaluateJavascript("""
                            $outbound;
                            $inbound;
                            shift_search.textContent='预定';
                            $outbound;
                            queries;
                        """.trimIndent()) {
                            results = it
                            done.countDown()
                        }
                    }
                }
                web.loadDataWithBaseURL(page, html, "text/html", "UTF-8", null)
            }
            assertTrue(done.await(10, TimeUnit.SECONDS))
            assertEquals("""["沙河","学院路"]""", results)
        }
    }
}
