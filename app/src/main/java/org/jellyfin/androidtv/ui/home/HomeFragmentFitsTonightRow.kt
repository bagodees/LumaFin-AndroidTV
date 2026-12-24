package org.jellyfin.androidtv.ui.home

import android.content.Context
import androidx.leanback.widget.HeaderItem
import androidx.leanback.widget.ListRow
import androidx.leanback.widget.Row
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.fitstonight.FitsTime
import org.jellyfin.androidtv.ui.fitstonight.FitsTonightRepository
import org.jellyfin.androidtv.ui.fitstonight.pickFits
import org.jellyfin.androidtv.ui.itemhandling.ItemRowAdapter
import org.jellyfin.androidtv.ui.presentation.CardPresenter
import org.jellyfin.androidtv.ui.presentation.MutableObjectAdapter
import org.jellyfin.sdk.api.client.ApiClient

/** "Fits in an hour" (#87): the Fits tonight picks for one hour as a Home row, in the same order. */
class HomeFragmentFitsTonightRow(
	private val api: ApiClient,
) : HomeFragmentRow {
	override suspend fun addToRowsAdapter(context: Context, cardPresenter: CardPresenter, rowsAdapter: MutableObjectAdapter<Row>) {
		val loaded = FitsTonightRepository(api).load()
		val items = pickFits(loaded.candidates, FitsTime.HOUR.minutes).values.flatten()
			.mapNotNull { loaded.items[it.candidate.id] }
		if (items.isEmpty()) return

		val header = HeaderItem(context.getString(R.string.home_section_fits_tonight))
		val rowAdapter = ItemRowAdapter(context, items, cardPresenter, rowsAdapter, true)
		val row = ListRow(header, rowAdapter)
		rowAdapter.setRow(row)
		rowAdapter.Retrieve()
		rowsAdapter.add(row)
	}
}
