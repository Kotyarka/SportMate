package ru.sportsnearby

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import ru.sportsnearby.databinding.ActivityProfileBinding

class ProfileFragment : Fragment(R.layout.activity_profile) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        ActivityProfileBinding.bind(view).back.setOnClickListener {
            findNavController().popBackStack()
        }
    }
}
