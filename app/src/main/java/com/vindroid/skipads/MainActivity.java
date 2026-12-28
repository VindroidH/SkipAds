package com.vindroid.skipads;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.vindroid.skipads.core.RuleTextParser;
import com.vindroid.skipads.engine.RuleFile;

public class MainActivity extends AppCompatActivity implements View.OnClickListener {
    private final String TAG = "SkipAds.MainActivity";

    TextView mConfigPathTextView;
    TextView mConfigDataTextView;
    Button mPermissionBtn;
    Button mConfigBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        mConfigPathTextView = findViewById(R.id.text_config_path);
        mConfigDataTextView = findViewById(R.id.text_config_data);
        mPermissionBtn = findViewById(R.id.btn_permission);
        mConfigBtn = findViewById(R.id.btn_config);

        mPermissionBtn.setOnClickListener(this);
        if (RuleFile.seedIfMissing(this)) {
            sendBroadcast(new Intent(Constants.ACTION_RULE_UPDATE).setPackage(getPackageName()));
        }
        findViewById(R.id.btn_bundled_rules).setOnClickListener(v -> {
            if (RuleFile.useBundled(this)) {
                sendBroadcast(new Intent(Constants.ACTION_RULE_UPDATE).setPackage(getPackageName()));
                toast("Reglas incluidas cargadas");
            } else {
                toast("Error: no se pudieron cargar las reglas incluidas");
            }
            showStatus();
        });
        final android.widget.CompoundButton dry = findViewById(R.id.switch_dry);
        dry.setChecked(getSharedPreferences("chain", MODE_PRIVATE).getBoolean("dry", false));
        dry.setOnCheckedChangeListener((b, on) -> {
            getSharedPreferences("chain", MODE_PRIVATE).edit().putBoolean("dry", on).apply();
            showStatus();
        });
        findViewById(R.id.btn_timing_reset).setOnClickListener(v -> {
            getSharedPreferences("timing", MODE_PRIVATE).edit().clear().apply();
            sendBroadcast(new Intent(Constants.ACTION_TIMING_RESET).setPackage(getPackageName()));
            showTiming();
        });
        findViewById(R.id.btn_diag).setOnClickListener(v -> {
            if (!isServiceEnabled()) {
                toast("Activa el servicio de accesibilidad de SkipAds primero");
                startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
                return;
            }
            sendBroadcast(new Intent(Constants.ACTION_DIAG_START).setPackage(getPackageName()));
        });
        findViewById(R.id.btn_dns_list).setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("*/*");
            startActivityForResult(pick, 12303);
        });
        findViewById(R.id.btn_chain_rules).setOnClickListener(v -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("*/*");
            startActivityForResult(pick, 12304);
        });
        final android.widget.EditText urlEdit = findViewById(R.id.edit_dns_url);
        final android.content.SharedPreferences prefs = getSharedPreferences("dns", MODE_PRIVATE);
        urlEdit.setText(prefs.getString("url", ""));
        findViewById(R.id.btn_dns_url).setOnClickListener(v -> {
            final String address = urlEdit.getText().toString().trim();
            toast("Descargando...");
            new Thread(() -> {
                String msg;
                try {
                    int count = DnsList.importFromUrl(getApplicationContext(), address);
                    prefs.edit().putString("url", address).apply();
                    msg = "Dominios cargados: " + count;
                } catch (Exception e) {
                    msg = "Error: " + e.getMessage();
                }
                final String result = msg;
                runOnUiThread(() -> toast(result));
            }).start();
        });
        findViewById(R.id.btn_dns).setOnClickListener(v -> {
            if (DnsFilterService.sRunning) {
                startService(new Intent(this, DnsFilterService.class)
                        .setAction(DnsFilterService.ACTION_STOP));
                toast("Filtro DNS desactivado");
                return;
            }
            Intent prepare = android.net.VpnService.prepare(this);
            if (prepare != null) {
                startActivityForResult(prepare, 12302);
            } else {
                startDns();
            }
        });
        findViewById(R.id.btn_shizuku).setOnClickListener(v -> new Thread(() -> {
            String result = ShizukuHelper.enable(getApplicationContext());
            runOnUiThread(() -> android.widget.Toast.makeText(
                    this, result, android.widget.Toast.LENGTH_LONG).show());
        }).start());
        mConfigBtn.setOnClickListener(this);

        mConfigDataTextView.setText(RuleSettings.getInstance(this).getRuleData());
    }

    @Override
    protected void onResume() {
        super.onResume();
        showTiming();
        showStatus();
    }

    private void showStatus() {
        android.content.SharedPreferences p = getSharedPreferences("chain", MODE_PRIVATE);
        RuleTextParser.Result r = RuleFile.load(this);
        java.util.TreeSet<String> pkgs = new java.util.TreeSet<String>();
        for (com.vindroid.skipads.core.Chain c : r.chains) {
            pkgs.add(c.packageName);
        }
        String last = p.getString("last", "");
        ((TextView) findViewById(R.id.text_status)).setText(
                "Servicio: " + (isServiceEnabled() ? "ACTIVO" : "APAGADO") + "\n"
                + "Cadenas: " + r.chains.size() + " " + pkgs + "\n"
                + "Ensayo: " + (p.getBoolean("dry", false) ? "SI" : "no") + "\n"
                + "Eventos: " + p.getInt("scans", 0) + "  Disparadores: " + p.getInt("hits", 0) + "\n"
                + "Ultimo: " + (last.isEmpty() ? "-" : last));
    }

    private void showTiming() {
        ((TextView) findViewById(R.id.text_timing)).setText(new TimingModel(this).summary());
    }

    private boolean isServiceEnabled() {
        String enabled = android.provider.Settings.Secure.getString(getContentResolver(),
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) {
            return false;
        }
        String cn = new android.content.ComponentName(this, SkipAdsService.class)
                .flattenToString();
        String shortCn = new android.content.ComponentName(this, SkipAdsService.class)
                .flattenToShortString();
        for (String part : enabled.split(":")) {
            if (part.equalsIgnoreCase(cn) || part.equalsIgnoreCase(shortCn)) {
                return true;
            }
        }
        return false;
    }

    private void toast(String text) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show();
    }

    private String readText(Uri uri) throws java.io.IOException {
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new java.io.IOException("sin acceso");
            }
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = in.read(chunk)) > 0) {
                buf.write(chunk, 0, n);
            }
            return new String(buf.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private void startDns() {
        startService(new Intent(this, DnsFilterService.class));
        toast("Filtro DNS activado");
    }

    @Override
    public void onClick(View v) {
        Intent intent;
        if (R.id.btn_permission == v.getId()) {
            try {
                intent = new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS);
                startActivity(intent);
            } catch (Exception e) {
                intent = new Intent(android.provider.Settings.ACTION_SETTINGS);
                startActivity(intent);
            }
        } else if (R.id.btn_config == v.getId()) {
            intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            startActivityForResult(intent, 12301);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 12302) {
            if (resultCode == RESULT_OK) {
                startDns();
            }
            return;
        }
        if (requestCode == 12303) {
            if (data != null && data.getData() != null) {
                try {
                    toast("Dominios cargados: " + DnsList.importFrom(this, data.getData()));
                } catch (Exception e) {
                    toast("Error: " + e.getMessage());
                }
            }
            return;
        }
        if (requestCode == 12304) {
            if (data != null && data.getData() != null) {
                try {
                    String text = readText(data.getData());
                    if (!RuleFile.save(this, text)) {
                        toast("Error: no se pudo guardar el archivo de reglas");
                        return;
                    }
                    RuleTextParser.Result parsed = RuleTextParser.parse(text);
                    sendBroadcast(new Intent(Constants.ACTION_RULE_UPDATE).setPackage(getPackageName()));
                    toast("Cadenas: " + parsed.chains.size() + ", errores: " + parsed.errors.size());
                } catch (Exception e) {
                    toast("Error: " + e.getMessage());
                }
            }
            return;
        }
        if (requestCode == 12301) {
            if (data != null) {
                Uri uri = data.getData();
                Log.d(TAG, "[onActivityResult] uri: " + uri);
                mConfigPathTextView.setText("Rule file: " + uri);
                boolean result = RuleSettings.getInstance(this).load(uri);
                if (result) {
                    mConfigDataTextView.setText(RuleSettings.getInstance(this).getRuleData());
                    Intent intent = new Intent(Constants.ACTION_RULE_UPDATE);
                    intent.setPackage(getPackageName());
                    sendBroadcast(intent);
                } else {
                    mConfigDataTextView.setText("The rule file has errors, cannot be loaded");
                }
            } else {
                Log.w(TAG, "[onActivityResult] uri is empty");
                mConfigPathTextView.setText("Rule file: WRONG PATH!");
                mConfigDataTextView.setText("");
            }
        }
    }
}