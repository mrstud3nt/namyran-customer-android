package ir.namyranservice.customer.domain

import org.junit.Assert.*
import org.junit.Test

class RequestPickerCatalogTest {
    @Test fun sixGroupsHaveDistinctArt() {
        val groups=listOf("صوتی و تصویری","شست‌وشو","یخچال و فریزر","پخت‌وپز","سرمایش، گرمایش و تهویه","لوازم خانگی کوچک")
        val mapped=groups.map(::groupArtKind)
        assertFalse(mapped.contains(null))
        assertEquals(6,mapped.toSet().size)
    }
    @Test fun audioAndDisplayStayDistinctEvenWithGenericIcon() {
        val devices=listOf("تلویزیون","مانیتور","ساندبار","سینمای خانگی","اسپیکر")
        val mapped=devices.map { deviceArtKind("television",it) }
        assertFalse(mapped.contains(null))
        assertEquals(5,mapped.toSet().size)
    }
    @Test fun brandSearchSupportsBothScriptsAndSpacing() {
        assertTrue(matchesRequestPicker("ال‌جی","LG",true))
        assertTrue(matchesRequestPicker("X.Vision","ایکس ویژن",true))
        assertTrue(matchesRequestPicker("سامسونگ","SamSung",true))
        assertFalse(matchesRequestPicker("سونی","Samsung",true))
    }
}
