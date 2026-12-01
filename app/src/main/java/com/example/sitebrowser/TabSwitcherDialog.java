package com.example.sitebrowser;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import java.util.ArrayList;
import java.util.List;

/**
 * থাম্বনেইলসহ ট্যাব সুইচার (ফিচার ৩)।
 */
public class TabSwitcherDialog extends DialogFragment {

    public interface Listener {
        void onNewTab();
    }

    private TabsManager tabs;
    private Listener listener;

    public static TabSwitcherDialog newInstance(TabsManager tabs, Listener listener) {
        TabSwitcherDialog d = new TabSwitcherDialog();
        d.tabs = tabs;
        d.listener = listener;
        return d;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        View view = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_tabs, null, false);

        GridView grid = view.findViewById(R.id.tabsGrid);
        grid.setAdapter(new Adapter());

        Button newTab = view.findViewById(R.id.newTabButton);
        newTab.setOnClickListener(v -> {
            dismiss();
            if (listener != null) {
                listener.onNewTab();
            }
        });
        Button done = view.findViewById(R.id.doneButton);
        done.setOnClickListener(v -> dismiss());

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(view)
                .create();
        return dialog;
    }

    private class Adapter extends BaseAdapter {
        private final List<String> ids;

        Adapter() {
            ids = new ArrayList<>(tabs.ids());
        }

        @Override
        public int getCount() {
            return ids.size();
        }

        @Override
        public Object getItem(int position) {
            return ids.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(final int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(requireContext())
                        .inflate(R.layout.item_tab, parent, false);
            }
            final String id = ids.get(position);
            ImageView thumb = convertView.findViewById(R.id.thumb);
            TextView title = convertView.findViewById(R.id.title);
            ImageButton close = convertView.findViewById(R.id.closeTab);

            android.webkit.WebView w = tabs.get(id);
            Bitmap tb = w == null ? null : TabsManager.thumbnail(w, 320, 200);
            if (tb != null) {
                thumb.setImageBitmap(tb);
            }

            String url = tabs.urlOf(id);
            title.setText(url == null ? "" : url);

            convertView.setOnClickListener(v -> {
                tabs.switchTo(id);
                dismiss();
            });
            close.setOnClickListener(v -> {
                tabs.closeTab(id);
                dismiss();
            });
            return convertView;
        }
    }
}