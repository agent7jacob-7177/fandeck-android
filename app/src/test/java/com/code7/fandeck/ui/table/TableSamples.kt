package com.code7.fandeck.ui.table

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.model.Photo

/** Athletes for the table tests: names, positions and countries from the mockup's deal (screen 1). */
object TableSamples {
    private val people =
        listOf(
            Triple("Erling Haaland", "forward", "Norway"),
            Triple("Megan Rapinoe", "wing half", "United States"),
            Triple("Sunil Chhetri", "forward", "India"),
            Triple("Harry Kane", "forward", "England"),
            Triple("Sam Kerr", "forward", "Australia"),
            Triple("Bukayo Saka", "winger", "England"),
            Triple("Alexia Putellas", "midfielder", "Spain"),
            Triple("Mohamed Salah", "forward", "Egypt"),
            Triple("Son Heung-min", "forward", "South Korea"),
            Triple("Kylian Mbappé", "forward", "France"),
            Triple("Lionel Messi", "forward", "Argentina"),
            Triple("Alex Example", "defender", "Norway"),
            Triple("Sam Example", "goalkeeper", "Ghana"),
            Triple("Kim Example", "midfielder", "Japan"),
            Triple("Ana Example", "defender", "Brazil"),
            Triple("Jo Example", "winger", "Canada"),
        )

    /** Every athlete but Sunil Chhetri has a photo; it is never fetched (tests supply the image). */
    val athletes: List<Athlete> =
        people.mapIndexed { i, (name, position, country) ->
            Athlete(
                id = "Q${i + 1}",
                name = name,
                sport = "soccer",
                reviewed = true,
                positions = listOf(position),
                countries = listOf(country),
                photo =
                    if (name == "Sunil Chhetri") {
                        null
                    } else {
                        Photo(url = "test://photo", pageUrl = "test://page", credit = "Test", licence = "CC0")
                    },
            )
        }

    fun cards(
        count: Int = 10,
        pinned: Set<String> = emptySet(),
        wildcards: Set<String> = emptySet(),
    ): List<TableCardUi> =
        athletes.take(count).map {
            TableCardUi(it, wildcard = it.id in wildcards, pinned = it.id in pinned, badge = null, slot = null)
        }

    /** Three bands, as in the TableCard goldens, so the crop is visible. */
    fun photo(): Bitmap {
        val bitmap = Bitmap.createBitmap(200, 399, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        listOf(
            android.graphics.Color.rgb(176, 96, 64),
            android.graphics.Color.GRAY,
            android.graphics.Color.rgb(40, 60, 120),
        ).forEachIndexed { band, color ->
            paint.color = color
            canvas.drawRect(0f, band * 133f, 200f, (band + 1) * 133f, paint)
        }
        return bitmap
    }
}
