package cn.edu.buaa.scp.net

import java.net.URI

private const val VENUE = "https://cgyy.buaa.edu.cn/venue"
private const val COURTS = "$VENUE/venue-introduce"
private const val BUS = "https://zhihuixiaoche.buaa.edu.cn"
private const val HOSPITAL = "https://xyy.buaa.edu.cn"
private const val CLINIC_HOME = "https://xyyhis.buaa.edu.cn/wehospital/microsite/nav/index"

/** i 北航办事中心的固定入口和校方移动页上的快捷入口。只在 Intent 中传枚举名。 */
enum class CampusService(val title: String, val url: String) {
    COURT("场地预约", "$COURTS?id=3"),
    BADMINTON("羽毛球", "$COURTS?typeId=156"),
    TABLE_TENNIS("乒乓球", "$COURTS?typeId=155"),
    SWIMMING("游泳", "$COURTS?typeId=159"),
    BILLIARDS("台球", "$COURTS?typeId=174"),
    RESERVATIONS("预约记录", "$VENUE/mobileOrders?id=15"),

    // 门诊首页是 CAS 回调地址。与 i 北航一致，首次访问和重试都从统一认证进入。
    CLINIC("门诊挂号", "https://${CasAuth.SSO_HOST}/login?service=${Html.urlEncode(CLINIC_HOME)}"),
    CLAIMS("公费报销", "https://xyyglzb.buaa.edu.cn/bhGfyl/login.jsp"),
    CHECKUP("职工体检", "https://bhtjyy.buaa.edu.cn/wx/index.html?hospCode=bhxyy#/"),
    GUIDE("就医指南", "$HOSPITAL/fwzn/jyzn.htm"),

    TICKETS("校车购票", "$BUS/"),
    FROM_SHAHE("沙河出发", "$BUS/"),
    FROM_XUEYUAN("学院路出发", "$BUS/"),
    BUS_ORDERS("校车订单", "$BUS/wechat/orderPage");

    val isVenue get() = url.startsWith("$VENUE/")
    val isBus get() = url.startsWith("$BUS/")
    val isPublic get() = url.startsWith("$HOSPITAL/")

    // 直接访问订单页会跳过校车系统的 CAS 登录。
    val entryUrl get() = if (isBus) TICKETS.url else url

    companion object {
        fun fromName(name: String?): CampusService? = entries.find { it.name == name }

        fun isSchoolPage(url: String): Boolean {
            val uri = runCatching { URI(url) }.getOrNull() ?: return false
            return uri.scheme == "https" && uri.host?.endsWith(".buaa.edu.cn") == true &&
                uri.rawUserInfo == null && (uri.port == -1 || uri.port == 443)
        }
    }
}

/** 登录中转可能丢失目的页。每次进入只恢复一次，避免用户返回时再次跳转。 */
class CampusNavigation(private val service: CampusService) {
    private var pending = true
    private var venueLogin = false

    /** 校方登录成功后会返回 HTTP Location。在发起请求前仅升级已知服务的 GET 地址，
     * 保留原始路径和查询参数，CAS 的 service 参数本身不能改写。 */
    fun secureRedirect(url: String, method: String): String? {
        if (method != "GET" || !url.startsWith("http://")) return null
        val secure = url.replaceFirst("http://", "https://")
        val prefix = when {
            service.isBus -> "$BUS/wechat/"
            service == CampusService.CLAIMS -> "https://xyyglzb.buaa.edu.cn/bhGfyl/"
            else -> return null
        }
        return secure.takeIf { it.startsWith(prefix) && CampusService.isSchoolPage(it) }
    }

    fun redirect(url: String): String? {
        if (!pending) return null
        val page = url.substringBefore('?').substringBefore('#')
        if (page == "$VENUE/login") venueLogin = true
        return when {
            service.isVenue && venueLogin && page == "$VENUE/home" -> service.url
            service == CampusService.BUS_ORDERS && page == "$BUS/wechat/indexPage" -> service.url
            else -> null
        }?.also { pending = false }
    }

    /** 只触发校方页面的「查询」。页面结构变动时保留原表单供手动选择。 */
    fun queryScript(url: String): String? {
        if (!pending || url.substringBefore('?').substringBefore('#') != "$BUS/wechat/indexPage") return null
        val from = when (service) {
            CampusService.FROM_SHAHE -> "沙河"
            CampusService.FROM_XUEYUAN -> "学院路"
            else -> return null
        }
        pending = false
        return """
            (function() {
              if (location.origin !== '$BUS' || location.pathname !== '/wechat/indexPage') return false;
              const start = () => document.querySelector('#start_station input');
              const end = () => document.querySelector('#end_station input');
              const swap = document.querySelector('#select_station > i');
              const query = document.querySelector('#shift_search');
              if (!start() || !end() || !swap || !query || query.textContent.trim() !== '查询') return false;
              if (start().value !== '$from' && end().value === '$from') swap.click();
              if (start().value !== '$from') return false;
              query.click();
              return true;
            })()
        """.trimIndent()
    }
}
