package com.example.tecapp;

import android.app.Activity;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The "?" screen: one tab explains how TEC is computed from carrier phase and how to read it,
 * the other (advanced) describes every column of the exported CSV.
 */
public class LearnActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_learn);
        EdgeToEdge.apply(this, findViewById(R.id.learn_root));

        findViewById(R.id.btn_learn_done).setOnClickListener(v -> finish());

        addColumns(R.id.csv_row_columns, R.array.csv_row_columns);
        addColumns(R.id.csv_signal_columns, R.array.csv_signal_columns);
        addColumns(R.id.csv_end_columns, R.array.csv_end_columns);
        addColumns(R.id.csv_clock_columns, R.array.csv_clock_columns);

        View tecPage = findViewById(R.id.page_tec);
        View csvPage = findViewById(R.id.page_csv);
        ScrollView scroll = findViewById(R.id.learn_scroll);
        // The RadioGroup restores its selection after rotation, which re-fires this listener.
        RadioGroup tabs = findViewById(R.id.learn_tabs);
        tabs.setOnCheckedChangeListener((group, checkedId) -> {
            boolean csv = checkedId == R.id.tab_csv;
            tecPage.setVisibility(csv ? View.GONE : View.VISIBLE);
            csvPage.setVisibility(csv ? View.VISIBLE : View.GONE);
            scroll.scrollTo(0, 0);
        });
    }

    /** Appends one name + description pair per two items of {@code arrayRes} to the card. */
    private void addColumns(int cardId, int arrayRes) {
        LinearLayout card = findViewById(cardId);
        String[] items = getResources().getStringArray(arrayRes);
        LayoutInflater inflater = getLayoutInflater();
        for (int i = 0; i + 1 < items.length; i += 2) {
            View row = inflater.inflate(R.layout.item_csv_column, card, false);
            ((TextView) row.findViewById(R.id.column_name)).setText(items[i]);
            ((TextView) row.findViewById(R.id.column_desc)).setText(items[i + 1]);
            card.addView(row);
        }
    }
}
