package ru.sportsnearby

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import ru.sportsnearby.databinding.FragmentUnavailableTabBinding

class UnavailableTabFragment : Fragment(R.layout.fragment_unavailable_tab) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        FragmentUnavailableTabBinding.bind(view).tabTitle.setText(requireArguments().getInt("title"))
    }
}
