package com.ejemplo.practicaxml;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.io.IOException;

public class MainActivity extends AppCompatActivity {
    
    private static final String TAG = "MainActivity";
    private ProgressBar progressBar;
    private EditText editTextResult;
    private EditText etBusca;
    private Button btnBuscar;
    private Button btnCopiar;
    private LinearLayout layoutProgress;
    private TextView tvBuscando;
    private boolean buscando = false;
    private String ultimoResultado = "";
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        
        // Inicializar vistas
        progressBar = findViewById(R.id.progressBar);
        editTextResult = findViewById(R.id.editTextResult);
        etBusca = findViewById(R.id.etBusca);
        btnBuscar = findViewById(R.id.btnBuscar);
        btnCopiar = findViewById(R.id.btnCopiar);
        layoutProgress = findViewById(R.id.layoutProgress);
        tvBuscando = findViewById(R.id.tvBuscando);
        
        // Configurar listener para el EditText de búsqueda
        etBusca.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || 
                actionId == EditorInfo.IME_ACTION_DONE ||
                (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                buscaWord();
                return true;
            }
            return false;
        });
        
        // Limpiar texto cuando se hace clic
        etBusca.setOnClickListener(v -> {
            if (etBusca.getText().toString().equals("Escribe una palabra...")) {
                etBusca.setText("");
            }
        });
        
        // Configurar botón copiar
        btnCopiar.setOnClickListener(v -> copiarAlPortapapeles());
    }
    
    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Limpiar recursos si es necesario
    }
    
    public void buscaWord(View view) {
        buscaWord();
    }
    
    public void buscaWord() {
        if (!buscando) {
            // Ocultar teclado
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(etBusca.getWindowToken(), 0);
            
            buscando = true;
            layoutProgress.setVisibility(View.VISIBLE);
            btnBuscar.setEnabled(false);
            btnCopiar.setVisibility(View.GONE);
            
            String word = etBusca.getText().toString().trim();
            if (TextUtils.isEmpty(word)) {
                word = "casa";
                etBusca.setText(word);
            }
            
            editTextResult.setText("");
            ultimoResultado = "";
            
            buscarDefinicion(word);
        } else {
            Toast.makeText(this, "Ya se está buscando...", Toast.LENGTH_SHORT).show();
        }
    }
    
    private void buscarDefinicion(String palabra) {
        GetXmlDefWord.fetchDefinition(palabra, new GetXmlDefWord.XmlResponseCallback() {
            @Override
            public void onSuccess(String jsonResponse) {
                runOnUiThread(() -> {
                    layoutProgress.setVisibility(View.INVISIBLE);
                    btnBuscar.setEnabled(true);
                    buscando = false;
                    
                    try {
                        processJSON(jsonResponse);
                    } catch (Exception e) {
                        Log.e(TAG, "Error al procesar respuesta: " + e.getMessage(), e);
                        mostrarError("Error al procesar la respuesta del servidor: " + e.getMessage());
                    }
                });
            }
            
            @Override
            public void onError(String errorMessage) {
                runOnUiThread(() -> {
                    layoutProgress.setVisibility(View.INVISIBLE);
                    btnBuscar.setEnabled(true);
                    buscando = false;
                    mostrarError(errorMessage);
                });
            }
        });
    }
    
    private void processJSON(String json) throws JSONException, IOException {
        editTextResult.setText(""); // Limpiar resultados anteriores
        
        if (json == null || json.trim().isEmpty()) {
            throw new IOException("Respuesta vacía o nula");
        }
        
        // Verificar si es respuesta de RAE API (formato diferente)
        try {
            JSONObject jsonObj = new JSONObject(json);
            
            // Formato RAE API
            if (jsonObj.has("definitions") || jsonObj.has("word")) {
                processRAEFormat(jsonObj);
                return;
            }
            
            // Verificar si es un objeto de error
            if (jsonObj.has("title") && jsonObj.has("message")) {
                String title = jsonObj.optString("title", "");
                String message = jsonObj.optString("message", "");
                String palabraBuscada = etBusca.getText().toString().trim();
                
                // Mensaje mejorado
                StringBuilder errorMsg = new StringBuilder();
                errorMsg.append("❌ Palabra no encontrada\n\n");
                errorMsg.append("Palabra buscada: ").append(palabraBuscada.isEmpty() ? "(vacía)" : palabraBuscada).append("\n\n");
                errorMsg.append("No se encontró esta palabra en el diccionario.\n");
                errorMsg.append("Verifica que esté escrita correctamente.\n\n");
                errorMsg.append("Ejemplos: casa, libro, hello, computer");
                
                mostrarError(errorMsg.toString());
                return;
            }
        } catch (JSONException e) {
            // No es un objeto, intentar como array
        }
        
        // Formato DictionaryAPI (array de entradas)
        StringBuilder definitionText = new StringBuilder();
        JSONArray entries;
        try {
            entries = new JSONArray(json);
        } catch (JSONException e) {
            // Si no es array ni objeto válido, mostrar error
            mostrarError("Formato de respuesta no reconocido.");
            return;
        }
        
        if (entries.length() == 0) {
            mostrarError("No se encontraron definiciones para esta palabra.");
            return;
        }
        
        // Procesar cada entrada (puede haber múltiples palabras)
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            
            String word = entry.optString("word", "");
            String phonetic = entry.optString("phonetic", "");
            JSONArray meanings = entry.optJSONArray("meanings");
            
            if (i > 0) {
                definitionText.append("\n\n");
            }
            
            definitionText.append("═══════════════════════════════════════\n");
            definitionText.append("📖 ").append(word);
            if (!phonetic.isEmpty()) {
                definitionText.append(" [").append(phonetic).append("]");
            }
            definitionText.append("\n");
            definitionText.append("═══════════════════════════════════════\n\n");
            
            if (meanings != null && meanings.length() > 0) {
                int meaningCount = 0;
                for (int j = 0; j < meanings.length(); j++) {
                    JSONObject meaning = meanings.getJSONObject(j);
                    String partOfSpeech = meaning.optString("partOfSpeech", "");
                    JSONArray definitions = meaning.optJSONArray("definitions");
                    
                    if (definitions != null && definitions.length() > 0) {
                        meaningCount++;
                        if (meaningCount > 1) {
                            definitionText.append("\n");
                        }
                        definitionText.append("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n");
                        definitionText.append("Definición ").append(meaningCount);
                        if (!partOfSpeech.isEmpty()) {
                            definitionText.append(" (").append(partOfSpeech).append(")");
                        }
                        definitionText.append("\n");
                        definitionText.append("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n\n");
                        
                        for (int k = 0; k < definitions.length(); k++) {
                            JSONObject definition = definitions.getJSONObject(k);
                            String definitionTextValue = definition.optString("definition", "");
                            String example = definition.optString("example", "");
                            
                            if (!definitionTextValue.isEmpty()) {
                                definitionText.append("• ").append(definitionTextValue).append("\n");
                                
                                if (!example.isEmpty()) {
                                    definitionText.append("  💡 Ejemplo: \"").append(example).append("\"\n");
                                }
                                if (k < definitions.length() - 1) {
                                    definitionText.append("\n");
                                }
                            }
                        }
                    }
                }
            }
        }
        
        if (definitionText.length() > 0) {
            ultimoResultado = definitionText.toString();
            editTextResult.setText(ultimoResultado);
            btnCopiar.setVisibility(View.VISIBLE);
        } else {
            mostrarError("No se encontraron definiciones para esta palabra.");
        }
    }
    
    private void processRAEFormat(JSONObject jsonObj) throws JSONException {
        editTextResult.setText(""); // Limpiar resultados anteriores
        
        StringBuilder definitionText = new StringBuilder();
        
        String word = jsonObj.optString("word", "");
        JSONArray definitions = jsonObj.optJSONArray("definitions");
        
        // Encabezado
        definitionText.append("═══════════════════════════════════════\n");
        definitionText.append("📖 ").append(word.isEmpty() ? "Definición" : word);
        definitionText.append(" (RAE)\n");
        definitionText.append("═══════════════════════════════════════\n\n");
        
        // Procesar definiciones de RAE
        if (definitions != null && definitions.length() > 0) {
            for (int i = 0; i < definitions.length(); i++) {
                JSONObject def = definitions.getJSONObject(i);
                String definition = def.optString("definition", "");
                String type = def.optString("type", "");
                
                if (!definition.isEmpty()) {
                    if (i > 0) {
                        definitionText.append("\n");
                    }
                    
                    definitionText.append("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n");
                    definitionText.append("Definición ").append(i + 1);
                    if (!type.isEmpty()) {
                        definitionText.append(" (").append(type).append(")");
                    }
                    definitionText.append("\n");
                    definitionText.append("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n\n");
                    
                    // Limpiar y formatear la definición
                    String cleanDef = definition
                        .replaceAll("<[^>]+>", "") // Remover HTML
                        .replaceAll("\\s+", " ") // Normalizar espacios
                        .trim();
                    
                    definitionText.append("• ").append(cleanDef).append("\n");
                }
            }
        } else {
            // Si no hay definiciones en el formato esperado, intentar otros campos
            String definition = jsonObj.optString("definition", "");
            if (!definition.isEmpty()) {
                String cleanDef = definition
                    .replaceAll("<[^>]+>", "")
                    .replaceAll("\\s+", " ")
                    .trim();
                definitionText.append("• ").append(cleanDef).append("\n");
            } else {
                definitionText.append("No se encontraron definiciones para esta palabra.");
            }
        }
        
        if (definitionText.length() > 0) {
            ultimoResultado = definitionText.toString();
            editTextResult.setText(ultimoResultado);
            btnCopiar.setVisibility(View.VISIBLE);
        } else {
            mostrarError("No se encontraron definiciones para esta palabra.");
        }
    }
    
    private void mostrarError(String mensaje) {
        editTextResult.setText(mensaje);
        ultimoResultado = "";
        btnCopiar.setVisibility(View.GONE);
        Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show();
        Log.e(TAG, mensaje);
    }
    
    private void copiarAlPortapapeles() {
        if (!ultimoResultado.isEmpty()) {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("Definición", ultimoResultado);
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, "Definición copiada al portapapeles", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "No hay nada para copiar", Toast.LENGTH_SHORT).show();
        }
    }
}

