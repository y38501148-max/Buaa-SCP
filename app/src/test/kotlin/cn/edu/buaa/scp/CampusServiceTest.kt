package cn.edu.buaa.scp

import cn.edu.buaa.scp.net.CampusNavigation
import cn.edu.buaa.scp.net.CampusService
import cn.edu.buaa.scp.net.CampusService.*
import org.junit.Assert.*
import org.junit.Test

class CampusServiceTest {
    @Test fun onlyKnownServicesCanBeLaunched() {
        assertNull(CampusService.fromName(null))
        assertNull(CampusService.fromName("https://it.buaa.edu.cn"))
        CampusService.entries.forEach {
            assertSame(it, CampusService.fromName(it.name))
            assertTrue(CampusService.isSchoolPage(it.url))
            assertTrue(CampusService.isSchoolPage(it.entryUrl))
        }
        for (url in listOf("http://sso.buaa.edu.cn", "https://buaa.edu.cn.invalid",
            "https://notbuaa.edu.cn", "https://other@sso.buaa.edu.cn", "javascript:void(0)", "")) {
            assertFalse(CampusService.isSchoolPage(url))
        }
    }

    @Test fun venueReturnsToSelectedSportOrOrderAfterLoginOnlyOnce() {
        val home = "https://cgyy.buaa.edu.cn/venue/home"
        val types = mapOf(BADMINTON to 156, TABLE_TENNIS to 155, SWIMMING to 159, BILLIARDS to 174)
        types.forEach { (service, type) -> assertTrue(service.url.endsWith("?typeId=$type")) }
        for (service in types.keys + listOf(COURT, RESERVATIONS)) {
            val route = CampusNavigation(service)
            assertNull(route.redirect(home))
            assertNull(route.redirect("https://cgyy.buaa.edu.cn/venue/login"))
            assertNull(route.redirect("https://sso.buaa.edu.cn/login"))
            assertNull(route.redirect("https://example.org/venue/home"))
            assertEquals(service.url, route.redirect("$home?source=cas"))
            assertNull(route.redirect(home))
        }
    }

    @Test fun busOrdersRequireLoginAndDoNotTriggerSearch() {
        assertEquals(TICKETS.url, BUS_ORDERS.entryUrl)
        val route = CampusNavigation(BUS_ORDERS)
        assertNull(route.queryScript(busPage))
        assertEquals(BUS_ORDERS.url, route.redirect(busPage))
        assertNull(route.redirect(busPage))
        assertNull(CampusNavigation(TICKETS).queryScript(busPage))
    }

    @Test fun busSearchIsScopedToOfficialQueryPage() {
        for ((service, station) in listOf(FROM_SHAHE to "沙河", FROM_XUEYUAN to "学院路")) {
            val route = CampusNavigation(service)
            assertNull(route.queryScript("https://example.org/wechat/indexPage"))
            assertNull(route.queryScript(BUS_ORDERS.url))
            assertTrue(route.queryScript(busPage)!!.contains(station))
            assertNull(route.queryScript(busPage))
        }
    }

    @Test fun clinicUsesTheSameCasEntryInWebViewAndExternalBrowser() {
        val expected = "https://sso.buaa.edu.cn/login?service=" +
            "https%3A%2F%2Fxyyhis.buaa.edu.cn%2Fwehospital%2Fmicrosite%2Fnav%2Findex"
        assertEquals(expected, CLINIC.entryUrl)
        assertEquals(expected, CLINIC.url)
        assertFalse(CLINIC.isPublic)
        assertTrue(CampusService.isSchoolPage("https://xyyhis.buaa.edu.cn/wehospital/microsite/nav/index"))
    }

    @Test fun onlyKnownGetRedirectsAreUpgradedBeforeLoading() {
        val bus = "http://zhihuixiaoche.buaa.edu.cn/wechat/CASLogin?ticket=test%2B123%3D"
        val claims = "http://xyyglzb.buaa.edu.cn/bhGfyl/index.jsp"
        for (service in listOf(TICKETS, FROM_XUEYUAN, FROM_SHAHE, BUS_ORDERS)) {
            val route = CampusNavigation(service)
            assertEquals(bus.replaceFirst("http:", "https:"), route.secureRedirect(bus, "GET"))
            assertNull(route.secureRedirect(bus, "POST"))
            assertNull(route.secureRedirect(claims, "GET"))
            assertNull(route.secureRedirect("http://zhihuixiaoche.buaa.edu.cn.invalid/wechat/CASLogin", "GET"))
            assertNull(route.secureRedirect("http://zhihuixiaoche.buaa.edu.cn/other", "GET"))
            assertNull(route.secureRedirect(TICKETS.url, "GET"))
        }
        val route = CampusNavigation(CLAIMS)
        assertEquals("https://xyyglzb.buaa.edu.cn/bhGfyl/index.jsp", route.secureRedirect(claims, "GET"))
        assertNull(route.secureRedirect(bus, "GET"))
        assertNull(CampusNavigation(CLINIC).secureRedirect(claims, "GET"))
    }

    @Test fun hospitalActionsUseSeparateDestinations() {
        assertTrue(CHECKUP.url.endsWith("?hospCode=bhxyy#/"))
        assertFalse(CLAIMS.isPublic)
        assertTrue(GUIDE.isPublic)
    }

    private val busPage = "https://zhihuixiaoche.buaa.edu.cn/wechat/indexPage"
}
