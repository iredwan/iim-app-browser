package com.example.sitebrowser;

import android.app.Dialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

/**
 * পেজে খুঁজুন (ফিচার ৭)।
 */
public class FindInPageDialog extends DialogFragment {

    private TabsManager tabs;

    public static FindInPageDialog newInstance(TabsManager tabs) {
        FindInPageDialog d = new FindInPageDialog();
        d.tabs = tabs;
        return d;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        View view = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_find, null, false);

        final EditText input = view.findViewById(R.id.findInput);
        Button next = view.findViewById(R.id.findNext);
        Button prev = view.findViewById(R.id.findPrev);

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (tabs.current() != null) {
                    tabs.current().findAllAsync(s.toString());
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        next.setOnClickListener(v -> {
            if (tabs.current() != null) {
                tabs.current().findNext(true);
            }
        });
        prev.setOnClickListener(v -> {
            if (tabs.current() != null) {
                tabs.current().findNext(false);
            }
        });

        return new AlertDialog.Builder(requireContext())
                .setTitle(R.string.action_find)
                .setView(view)
                .setNegativeButton(R.string.find_close, (d, w) -> {
                    if (tabs.current() != null) {
                        tabs.current().clearMatches();
                    }
                })
                .create();
    }
}