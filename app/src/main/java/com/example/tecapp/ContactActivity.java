package com.example.tecapp;

import android.app.Activity;
import android.os.Bundle;

/** Contact the team by email, and share a recording (with a choice of location and encryption). */
public class ContactActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_contact);
        EdgeToEdge.apply(this, findViewById(R.id.contact_root));

        findViewById(R.id.btn_contact_done).setOnClickListener(v -> finish());
        findViewById(R.id.btn_email).setOnClickListener(v -> ContactEmail.compose(this));
        findViewById(R.id.btn_share_recording).setOnClickListener(v -> RecordingSharer.start(this));
    }
}
