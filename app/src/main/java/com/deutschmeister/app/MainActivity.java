
package com.deutschmeister.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 48, 32, 32);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setBackgroundColor(Color.rgb(245, 247, 250));

        TextView title = new TextView(this);
        title.setText("DeutschMeister");
        title.setTextSize(28);
        title.setTextColor(Color.rgb(25, 45, 80));
        title.setGravity(Gravity.CENTER);
        layout.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("B2-Beruf • Dein persönlicher Trainer");
        subtitle.setTextSize(16);
        subtitle.setTextColor(Color.DKGRAY);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, 16, 0, 40);
        layout.addView(subtitle);

        addButton(layout, "📚 Biblioteca B2-Beruf");
        addButton(layout, "✍️ Antrenament");
        addButton(layout, "🔄 Repetiții");
        addButton(layout, "📊 Progresul meu");

        setContentView(layout);
    }

    private void addButton(LinearLayout layout, String text) {

        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(17);
        button.setAllCaps(false);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        params.setMargins(0, 8, 0, 8);
        layout.addView(button, params);

        button.setOnClickListener(v ->
                Toast.makeText(
                        this,
                        text + " – în curând!",
                        Toast.LENGTH_SHORT
                ).show()
        );
    }
}
