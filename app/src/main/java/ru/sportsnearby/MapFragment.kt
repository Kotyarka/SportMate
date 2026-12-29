package ru.sportsnearby

import android.app.Activity
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import ru.sportsnearby.databinding.FragmentMapBinding

class MapFragment : Fragment(R.layout.fragment_map) {
    private var binding: FragmentMapBinding? = null
    private val model: EventViewModel by viewModels()
    private val registrations by lazy { LocalRegistrations(requireContext().applicationContext) }
    private val preferences by lazy { FilterPreferences(requireContext().applicationContext) }
    private var data: EventData? = null

    private val eventsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == EventsActivity.EDIT_FILTERS) openFilters()
    }

    private val filtersLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val value = result.data?.getParcelableExtra<FilterSelection>(FiltersActivity.EXTRA_FILTERS)
            if (value != null) {
                model.filters = value
                preferences.save(value)
                renderEvents()
                eventsLauncher.launch(EventsActivity.intent(requireContext(), value, model.query))
            }
        }
    }

    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.let {
                    model.query = it
                    binding?.searchInput?.setText(it)
                }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val binding = FragmentMapBinding.bind(view)
        this.binding = binding

        binding.searchInput.setText(model.query)
        binding.searchInput.doAfterTextChanged {
            model.query = it?.toString().orEmpty()
            renderEvents()
        }
        binding.searchInput.setOnEditorActionListener { _, _, _ ->
            val keyboard = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            keyboard.hideSoftInputFromWindow(binding.searchInput.windowToken, 0)
            binding.searchInput.clearFocus()
            true
        }

        binding.filterButton.setOnClickListener { openFilters() }
        binding.voiceButton.setOnClickListener { startVoiceSearch() }
        binding.avatar.setOnClickListener { (requireActivity() as MainActivity).openProfile() }
        binding.createButton.setOnClickListener { sectionUnavailable() }

        binding.mapPanel.onZoomChanged = { model.zoom = it }
        binding.mapPanel.onMarkerClick = { group ->
            model.filters?.let { filters ->
                eventsLauncher.launch(EventsActivity.intent(requireContext(), filters, model.query, group))
            }
        }
        binding.mapPanel.setZoom(model.zoom)

        model.state.observe(viewLifecycleOwner) { state ->
            when (state) {
                LoadState.Loading -> {
                    data = null
                    showState(R.string.loading, null, null, true)
                }
                LoadState.Error -> {
                    data = null
                    showState(R.string.load_error, R.string.load_error_detail, R.string.retry, false) { model.reload() }
                }
                is LoadState.Ready -> {
                    data = state.data
                    val catalog = state.data.catalog
                    model.filters = catalog.normalize(model.filters ?: preferences.read() ?: catalog.mainDefaults(), true)
                    renderEvents()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        renderEvents()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }

    private fun renderEvents() {
        val binding = binding ?: return
        val dataset = data ?: return
        val filters = model.filters ?: return
        binding.sportChips.renderChips(dataset.catalog.sports, filters.sport, outlined = true) { selected ->
            model.filters = filters.copy(sport = selected).also(preferences::save)
            renderEvents()
        }
        if (!dataset.catalog.isUsable) {
            showState(R.string.no_options, null, R.string.retry, false) { model.reload() }
            return
        }
        val matches = dataset.matching(filters, model.query)
        if (matches.isEmpty()) {
            binding.mapPanel.submitEvents(dataset.catalog, emptyList())
            showState(R.string.no_events, R.string.no_events_detail, R.string.reset_filters, false) {
                model.filters = dataset.catalog.mainDefaults().also(preferences::save)
                binding.searchInput.setText("")
                renderEvents()
            }
        } else {
            binding.mapState.visible(false)
            binding.mapPanel.visible(true)
            binding.mapPanel.submitEvents(dataset.catalog, matches.map { event ->
                event.copy(freePlaces = registrations.availablePlaces(event))
            })
        }
    }

    private fun showState(title: Int, message: Int?, action: Int?, loading: Boolean, onClick: (() -> Unit)? = null) {
        val binding = binding ?: return
        binding.mapPanel.visible(false)
        binding.mapState.visible(true)
        binding.progress.visible(loading)
        binding.stateTitle.setText(title)
        binding.stateMessage.visible(message != null)
        message?.let { binding.stateMessage.setText(it) }
        binding.stateAction.visible(action != null)
        action?.let { binding.stateAction.setText(it) }
        binding.stateAction.setOnClickListener { onClick?.invoke() }
    }

    private fun openFilters() {
        val intent = Intent(requireContext(), FiltersActivity::class.java)
        model.filters?.let { intent.putExtra(FiltersActivity.EXTRA_FILTERS, it) }
        intent.putExtra(FiltersActivity.EXTRA_QUERY, model.query)
        filtersLauncher.launch(intent)
    }

    private fun startVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.search_hint))
        }
        try { voiceLauncher.launch(intent) }
        catch (_: ActivityNotFoundException) {
            Toast.makeText(requireContext(), R.string.voice_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    private fun sectionUnavailable() {
        Toast.makeText(requireContext(), R.string.not_in_assignment, Toast.LENGTH_SHORT).show()
    }
}
