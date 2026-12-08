package com.example.reserba.ui

import android.content.Intent
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.example.reserba.data.MockData
import com.example.reserba.databinding.FragmentProfileBinding
import com.example.reserba.model.Role
import com.example.reserba.util.TimeUtils

class ProfileFragment : Fragment() {

    private var _b: FragmentProfileBinding? = null
    private val b get() = _b!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _b = FragmentProfileBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        refresh()

        b.btnEditContact.setOnClickListener { showEditContactDialog() }

        b.btnLogout.setOnClickListener {
            MockData.logout()
            startActivity(
                Intent(requireContext(), LoginActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
        }
    }

    private fun refresh() {
        if (_b == null) return
        val user = MockData.currentUser ?: return

        b.tvProfileName.text = user.fullName
        b.tvProfileRole.text = when (user.role) {
            Role.STUDENT -> "Student / Organization Representative"
            Role.FACULTY -> "Faculty / Staff"
            Role.ADMIN -> "Room Administrator"
        }

        val contactStr = if (user.contactNumber.isBlank()) "Not set" else user.contactNumber
        b.tvProfileDetail.text = "Email: ${user.email}\nContact Number: $contactStr\nID number: ${user.idNumber}\nOrganization / department: ${user.organization}\nRegistered: ${TimeUtils.formatDateTime(user.createdAt)}"
    }

    private fun showEditContactDialog() {
        val user = MockData.currentUser ?: return
        val input = EditText(requireContext())
        input.hint = "Enter contact number (11 digits)"
        input.inputType = InputType.TYPE_CLASS_PHONE
        input.filters = arrayOf(InputFilter.LengthFilter(11))
        input.setText(user.contactNumber)
        input.setSelection(user.contactNumber.length)

        val container = FrameLayout(requireContext())
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        val margin = (16 * resources.displayMetrics.density).toInt()
        params.setMargins(margin, margin / 2, margin, margin / 2)
        input.layoutParams = params
        container.addView(input)

        AlertDialog.Builder(requireContext())
            .setTitle("Edit Contact Number")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val newContact = input.text.toString().trim()
                if (newContact.isNotBlank() && !newContact.matches(Regex("^\\d{11}$"))) {
                    requireContext().toast("Contact number must be exactly 11 digits.")
                    return@setPositiveButton
                }
                MockData.updateUserContactNumber(user.uid, newContact)
                requireContext().toast("Contact number updated.")
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
