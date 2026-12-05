package com.leaf.pinterestrecovery;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
  LinearLayout root, items; EditText search; ArrayList<String> saved = new ArrayList<>();
  final int PICK=42;
  public void onCreate(Bundle b){ super.onCreate(b); getWindow().setStatusBarColor(0xffb51f36); getWindow().setNavigationBarColor(0xff8f1729); build(); }
  void build(){
    root=new LinearLayout(this); root.setOrientation(1); root.setPadding(20,20,20,12); root.setBackgroundColor(0xfffff8f6);
    TextView title=new TextView(this); title.setText("LeafPinterestRecovery"); title.setTextSize(25); title.setTextColor(0xffa51d32); title.setTypeface(null,1); root.addView(title);
    TextView sub=new TextView(this); sub.setText("Ta bibliothèque d’inspiration personnelle"); sub.setTextColor(0xff66585a); root.addView(sub);
    search=new EditText(this); search.setSingleLine(true); search.setHint("Rechercher dans ma bibliothèque…"); root.addView(search);
    Button add=new Button(this); add.setText("Importer une image ou une vidéo"); add.setOnClickListener(v->pick()); root.addView(add);
    TextView heading=new TextView(this); heading.setText("Ma bibliothèque"); heading.setTextSize(20); heading.setPadding(0,18,0,8); root.addView(heading);
    ScrollView scroll=new ScrollView(this); items=new LinearLayout(this); items.setOrientation(1); scroll.addView(items); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int before,int count){render();} public void afterTextChanged(android.text.Editable e){}});
    render(); setContentView(root);
  }
  void pick(){ Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("image/*"); i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"}); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i,PICK); }
  protected void onActivityResult(int r,int c,Intent d){ super.onActivityResult(r,c,d); if(r==PICK&&c==RESULT_OK&&d!=null){ Uri u=d.getData(); if(u!=null){ getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION); saved.add(u.toString()); render(); Toast.makeText(this,"Contenu ajouté à la bibliothèque",Toast.LENGTH_SHORT).show(); } } }
  void render(){ if(items==null)return; items.removeAllViews(); String q=search.getText()==null?"":search.getText().toString().toLowerCase(); if(saved.isEmpty()){ TextView empty=new TextView(this); empty.setText("Aucun contenu pour le moment. Utilise Importer pour ajouter tes images et vidéos."); empty.setPadding(8,20,8,20); items.addView(empty); } for(String s:saved){ if(!s.toLowerCase().contains(q))continue; TextView row=new TextView(this); row.setText("📌  "+s); row.setPadding(12,16,12,16); items.addView(row); } }
}
