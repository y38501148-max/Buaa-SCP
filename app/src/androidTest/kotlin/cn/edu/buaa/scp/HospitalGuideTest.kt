package cn.edu.buaa.scp

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 在离线 HTML 上运行与校医院 WebView 相同的排版脚本。 */
@RunWith(AndroidJUnit4::class)
class HospitalGuideTest {
    private fun render(path: String, html: String, check: String): String {
        val ready = CountDownLatch(1)
        var result = ""
        ActivityScenario.launch(FollowUpTestActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val guide = activity.assets.open("hospital-guide.js").bufferedReader().use { it.readText() }
                val web = WebView(activity)
                activity.frame.addView(web)
                web.settings.javaScriptEnabled = true
                web.settings.blockNetworkLoads = true
                web.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        view.evaluateJavascript("$guide;\n$check") {
                            result = it
                            ready.countDown()
                        }
                    }
                }
                web.loadDataWithBaseURL("https://xyy.buaa.edu.cn$path", html, "text/html", "UTF-8", null)
            }
            assertTrue(ready.await(8, TimeUnit.SECONDS))
            scenario.onActivity {
                val web = it.frame.getChildAt(0) as WebView
                it.frame.removeView(web)
                web.destroy()
            }
        }
        return result
    }

    @Test fun searchFiltersOfficialLinks() {
        val html = """
            <div class="main_conRCb"><ul>
            <li><a href="../info/1099/1.htm"><em>就诊须知</em></a></li>
            <li><a href="../info/1099/2.htm"><em>挂号流程</em></a></li>
            </ul></div>
        """
        val result = render("/fwzn/jyzn.htm", html, """
            const field = document.querySelector('input');
            field.value = '挂号';
            field.dispatchEvent(new Event('input'));
            Array.from(document.querySelectorAll('li:not([hidden]) a'), a => a.pathname);
        """)
        assertEquals("""["/info/1099/2.htm"]""", result)
    }

    @Test fun articleKeepsTextImagesAndScrollableTable() {
        val html = """
            <div class="main_contit"><h2>标题</h2><p>时间：2026-01-01</p></div>
            <div class="main_conDiv"><div class="v_news_content">
            <p style="width:900px">段落</p><img width="820">
            <table><tr><td>单元格</td></tr></table>
            </div></div>
        """
        val result = render("/info/1099/1.htm", html, """
            [document.querySelector('main h1').textContent,
             document.querySelector('main p').textContent, document.querySelector('main p').style.width,
             document.querySelector('main img').hasAttribute('width'),
             document.querySelector('.table-scroll td').textContent];
        """)
        assertEquals("""["标题","段落","",false,"单元格"]""", result)
    }

    @Test fun unrecognizedArticleKeepsOriginalPage() {
        assertEquals("\"原文\"", render("/info/1099/1.htm", "<article>原文</article>", "document.body.textContent"))
    }
}
