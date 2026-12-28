package ru.sportsnearby

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.SeekBar
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import ru.sportsnearby.databinding.ActivityFiltersBinding

class FiltersActivity : AppCompatActivity() {
    private lateinit var binding: ActivityFiltersBinding
    private val model: EventViewModel by viewModels()
    private var data: EventData? = null
    private var initialSelection: FilterSelection? = null
    private var searchQuery = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFiltersBinding.inflate(layoutInflater)
        setContentView(binding.root)
        @Suppress("DEPRECATION")
        initialSelection = intent.getParcelableExtra(EXTRA_FILTERS)
        searchQuery = intent.getStringExtra(EXTRA_QUERY).orEmpty()
        binding.backButton.setOnClickListener { finish() }
        binding.stateAction.setOnClickListener { model.reload() }
        binding.applyButton.setOnClickListener {
            model.filters?.let {
                setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_FILTERS, it))
                finish()
            }
        }
        binding.districtPicker.setOnClickListener { openDistricts() }
        binding.distanceSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val catalog = data?.catalog ?: return
                val selection = model.filters ?: return
                if (fromUser) {
                    model.filters = selection.copy(maxDistance = catalog.minDistance + progress)
                    refreshCount()
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        model.state.observe(this) { state ->
            when (state) {
                LoadState.Loading -> {
                    data = null
                    showState(R.string.loading_filters, loading = true)
                }
                LoadState.Error -> {
                    data = null
                    showState(R.string.load_error, R.string.load_error_detail, retry = true)
                }
                is LoadState.Ready -> {
                    data = state.data
                    val catalog = state.data.catalog
                    if (!catalog.isUsable) {
                        showState(R.string.no_options, retry = true)
                        return@observe
                    }
                    model.filters = catalog.normalize(model.filters ?: initialSelection ?: catalog.defaults, false)
                    binding.filterState.visible(false)
                    binding.filterScroll.visible(true)
                    binding.applyButton.visible(true)
                    renderChoices()
                }
            }
        }
    }

    private fun renderChoices() {
        val catalog = data?.catalog ?: return
        val filters = model.filters ?: return
        binding.sportChips.renderChips(catalog.filterSports, filters.sport, false) {
            model.filters = model.filters?.copy(sport = it)
            renderChoices()
        }
        binding.dayChips.renderChips(catalog.days, filters.day, false) {
            model.filters = model.filters?.copy(day = it)
            renderChoices()
        }
        binding.levelChips.renderChips(catalog.levels, filters.level, false) {
            model.filters = model.filters?.copy(level = it)
            renderChoices()
        }
        binding.districtPicker.text = catalog.label(catalog.districts, filters.district)
        binding.distanceSlider.max = catalog.maxDistance - catalog.minDistance
        binding.distanceSlider.progress = filters.maxDistance - catalog.minDistance
        refreshCount()
    }

    private fun refreshCount() {
        val dataset = data ?: return
        val filters = model.filters ?: return
        binding.distanceLabel.text = getString(R.string.distance_value, filters.maxDistance)
        val count = dataset.matching(filters, searchQuery).size
        binding.applyButton.text = showEventsText(count)
    }

    private fun openDistricts() {
        val catalog = data?.catalog ?: return
        val filters = model.filters ?: return
        val popup = PopupMenu(this, binding.districtPicker)
        catalog.districts.forEachIndexed { index, district ->
            popup.menu.add(0, index + 1, index, district.label)
        }
        popup.setOnMenuItemClickListener { item ->
            val chosen = catalog.districts[item.itemId - 1]
            model.filters = filters.copy(district = chosen.id)
            renderChoices()
            true
        }
        popup.show()
    }

    private fun showState(title: Int, message: Int? = null, loading: Boolean = false, retry: Boolean = false) {
        binding.filterScroll.visible(false)
        binding.applyButton.visible(false)
        binding.filterState.visible(true)
        binding.progress.visible(loading)
        binding.stateTitle.setText(title)
        binding.stateMessage.visible(message != null)
        message?.let { binding.stateMessage.setText(it) }
        binding.stateAction.visible(retry)
    }

    companion object {
        const val EXTRA_FILTERS = "ru.sportsnearby.FILTERS"
        const val EXTRA_QUERY = "ru.sportsnearby.QUERY"
    }
}
