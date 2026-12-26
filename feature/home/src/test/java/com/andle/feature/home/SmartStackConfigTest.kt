package com.andle.feature.home

import com.andle.feature.widgets.SmartCard
import com.andle.feature.widgets.SmartStackConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartStackConfigTest {

    @Test
    fun `default order lists the four built-in cards`() {
        val config = SmartStackConfig()
        assertEquals(
            listOf(SmartCard.CLOCK, SmartCard.WEATHER, SmartCard.CALENDAR, SmartCard.BATTERY),
            config.orderedCards(),
        )
        assertEquals(4, config.cardCount)
    }

    @Test
    fun `custom order and disabled cards are respected`() {
        val config = SmartStackConfig(
            order = "battery,clock",
            showWeather = false,
            showCalendar = false,
        )
        assertEquals(listOf(SmartCard.BATTERY, SmartCard.CLOCK), config.orderedCards())
    }

    @Test
    fun `added app widgets join the stack in order`() {
        val config = SmartStackConfig(
            order = "clock,weather,calendar,battery,widget:42,widget:7",
            widgetIds = listOf(42, 7),
        )
        val cards = config.orderedCards()
        assertEquals(6, cards.size)
        assertEquals(SmartCard.AppWidget(42), cards[4])
        assertEquals(SmartCard.AppWidget(7), cards[5])
    }

    @Test
    fun `widget tokens are ignored when the widget is no longer in the stack`() {
        val config = SmartStackConfig(
            order = "clock,widget:99,weather",
            widgetIds = emptyList(),
        )
        assertEquals(
            listOf(SmartCard.CLOCK, SmartCard.WEATHER, SmartCard.CALENDAR, SmartCard.BATTERY),
            config.orderedCards(),
        )
    }

    @Test
    fun `widgets without an order token are appended so they are never lost`() {
        val config = SmartStackConfig(order = "weather", widgetIds = listOf(5))
        val cards = config.orderedCards()
        assertEquals(SmartCard.WEATHER, cards.first())
        assertTrue(cards.contains(SmartCard.AppWidget(5)))
        assertEquals(5, cards.size)
    }
}
