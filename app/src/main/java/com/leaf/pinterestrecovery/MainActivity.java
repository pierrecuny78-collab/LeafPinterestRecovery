package com.leaf.pinterestrecovery;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
  LinearLayout root, items;
  EditText search;
  ArrayList<MediaItem> saved = new ArrayList<>();
  final int PICK=42;
  File store;

  static class MediaItem {
    String path, name, mime, source;
    MediaItem(String p,String n,String m,String s){path=p;name=n;mime=m;source=s;}
  }

  public void onCreate(Bundle b){
    super.onCreate(b);
    getWindow().setStatusBarColor(0xffb51f36);
    getWindow().setNavigationBarColor(0xff8f1729);
    store=new File(getFilesDir(),"library");
    if(!store.exists()) store.mkdirs();
    loadSaved();
    build();
    handleIncoming(getIntent());
  }

  @Override protected void onNewIntent(Intent intent){
    super.onNewIntent(intent);
    setIntent(intent);
    handleIncoming(intent);
  }

  void build(){
    root=new LinearLayout(this); root.setOrientation(1); root.setPadding(20,20,20,12); root.setBackgroundColor(0xfffff8f6);
    TextView title=new TextView(this); title.setText("LeafPinterestRecovery"); title.setTextSize(25); title.setTextColor(0xffa51d32); title.setTypeface(null,1); root.addView(title);
    TextView sub=new TextView(this); sub.setText("Reçois et conserve tes inspirations"); sub.setTextColor(0xff66585a); root.addView(sub);
    search=new EditText(this); search.setSingleLine(true); search.setHint("Rechercher dans ma bibliothèque…"); root.addView(search);
    Button add=new Button(this); add.setText("Importer une image ou une vidéo"); add.setOnClickListener(v->pick()); root.addView(add);
    TextView heading=new TextView(this); heading.setText("Ma bibliothèque"); heading.setTextSize(20); heading.setPadding(0,18,0,8); root.addView(heading);
    ScrollView scroll=new ScrollView(this); items=new LinearLayout(this); items.setOrientation(1); scroll.addView(items); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int before,int count){render();} public void afterTextChanged(android.text.Editable e){}});
    render(); setContentView(root);
  }

  void pick(){
    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
    i.setType("*/*");
    i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"});
    i.addCategory(Intent.CATEGORY_OPENABLE);
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    startActivityForResult(i,PICK);
  }

  protected void onActivityResult(int r,int c,Intent d){
    super.onActivityResult(r,c,d);
    if(r==PICK&&c==RESULT_OK&&d!=null&&d.getData()!=null) importUri(d.getData(),"Import local");
  }

  void handleIncoming(Intent intent){
    if(intent==null)return;
    String action=intent.getAction();
    if(Intent.ACTION_SEND.equals(action)){
      Uri u=intent.getParcelableExtra(Intent.EXTRA_STREAM);
      if(u!=null) importUri(u,"Partagé depuis une application");
      else {
        CharSequence text=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if(text!=null) saveLink(text.toString());
      }
    } else if(Intent.ACTION_SEND_MULTIPLE.equals(action)){
      ArrayList<Uri> list=intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
      if(list!=null) for(Uri u:list) if(u!=null) importUri(u,"Partagé depuis une application");
    }
  }

  void importUri(Uri uri,String source){
    String mime=getContentResolver().getType(uri);
    if(mime==null)mime="application/octet-stream";
    String name=queryName(uri);
    String ext=extension(name,mime);
    String safe="media_"+System.currentTimeMillis()+"_"+UUID.randomUUID().toString().substring(0,8)+ext;
    File out=new File(store,safe);
    try(InputStream in=getContentResolver().openInputStream(uri); OutputStream os=new FileOutputStream(out)){
      if(in==null)throw new IOException("Flux indisponible");
      byte[] buffer=new byte[8192]; int n;
      while((n=in.read(buffer))!=-1)os.write(buffer,0,n);
      saved.add(new MediaItem(out.getAbsolutePath(),name,mime,source));
      persistSaved();
      render();
      Toast.makeText(this,"Contenu reçu dans LeafPinterestRecovery",Toast.LENGTH_SHORT).show();
    }catch(Exception e){
      Toast.makeText(this,"Impossible de copier ce contenu : "+e.getMessage(),Toast.LENGTH_LONG).show();
    }
  }

  void saveLink(String link){
    String encoded=android.util.Base64.encodeToString(link.getBytes(java.nio.charset.StandardCharsets.UTF_8),android.util.Base64.NO_WRAP);
    saved.add(new MediaItem("LINK:"+encoded,link,"text/uri-list","Lien partagé"));
    persistSaved(); render();
    Toast.makeText(this,"Lien ajouté à ta bibliothèque",Toast.LENGTH_SHORT).show();
  }

  String queryName(Uri uri){
    String name=uri.getLastPathSegment();
    try(Cursor c=getContentResolver().query(uri,null,null,null,null)){
      if(c!=null&&c.moveToFirst()){
        int i=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
        if(i>=0)name=c.getString(i);
      }
    }catch(Exception ignored){}
    return name==null?"Contenu importé":name;
  }

  String extension(String name,String mime){
    int dot=name.lastIndexOf('.');
    if(dot>=0&&dot<name.length()-1)return name.substring(dot);
    if(mime.equals("image/png"))return ".png";
    if(mime.equals("image/webp"))return ".webp";
    if(mime.equals("video/mp4"))return ".mp4";
    if(mime.equals("video/webm"))return ".webm";
    if(mime.equals("image/jpeg"))return ".jpg";
    return ".bin";
  }

  void persistSaved(){
    StringBuilder b=new StringBuilder();
    for(MediaItem m:saved){
      b.append(android.util.Base64.encodeToString(m.path.getBytes(),android.util.Base64.NO_WRAP)).append("|")
       .append(android.util.Base64.encodeToString(m.name.getBytes(),android.util.Base64.NO_WRAP)).append("|")
       .append(android.util.Base64.encodeToString(m.mime.getBytes(),android.util.Base64.NO_WRAP)).append("|")
       .append(android.util.Base64.encodeToString(m.source.getBytes(),android.util.Base64.NO_WRAP)).append("\n");
    }
    getPreferences(0).edit().putString("library_items",b.toString()).apply();
  }

  void loadSaved(){
    String raw=getPreferences(0).getString("library_items","");
    for(String line:raw.split("\n")){
      String[] p=line.split("\\|",-1);
      if(p.length!=4)continue;
      try{
        saved.add(new MediaItem(dec(p[0]),dec(p[1]),dec(p[2]),dec(p[3])));
      }catch(Exception ignored){}
    }
  }

  String dec(String s){return new String(android.util.Base64.decode(s,android.util.Base64.DEFAULT),java.nio.charset.StandardCharsets.UTF_8);}

  void render(){
    if(items==null)return;
    items.removeAllViews();
    String q=search.getText()==null?"":search.getText().toString().toLowerCase();
    if(saved.isEmpty()){
      TextView empty=new TextView(this); empty.setText("Aucun contenu. Depuis Pinterest, utilise Partager puis LeafPinterestRecovery pour le recevoir ici."); empty.setPadding(8,20,8,20); items.addView(empty);
    }
    for(MediaItem m:saved){
      if(!(m.name.toLowerCase().contains(q)||m.path.toLowerCase().contains(q)))continue;
      LinearLayout card=new LinearLayout(this); card.setOrientation(1); card.setPadding(10,12,10,12);
      TextView label=new TextView(this); label.setText((m.mime.startsWith("video/")?"▶  ":"🖼  ")+m.name); label.setTextSize(16); label.setTextColor(0xff34282a); card.addView(label);
      TextView info=new TextView(this); info.setText(m.source+" • "+m.mime); info.setTextColor(0xff76686a); card.addView(info);
      if(m.path.startsWith("LINK:")){
        TextView link=new TextView(this); link.setText(dec(m.path.substring(5))); link.setTextColor(0xffa51d32); card.addView(link);
        Button open=new Button(this); open.setText("Ouvrir le lien"); open.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(dec(m.path.substring(5)))));}catch(Exception e){Toast.makeText(this,"Aucune application ne peut ouvrir ce lien",Toast.LENGTH_SHORT).show();}}); card.addView(open);
      } else if(m.mime.startsWith("image/")){
        ImageView preview=new ImageView(this);
        preview.setAdjustViewBounds(true); preview.setMaxHeight(420);
        Bitmap bitmap=BitmapFactory.decodeFile(m.path);
        if(bitmap!=null)preview.setImageBitmap(bitmap);
        card.addView(preview);
      } else if(m.mime.startsWith("video/")){
        Button play=new Button(this); play.setText("Lire la vidéo");
        play.setOnClickListener(v->{VideoView vv=new VideoView(this); vv.setVideoPath(m.path); new AlertDialog.Builder(this).setTitle(m.name).setView(vv).setPositiveButton("Fermer",(a,b)->vv.stopPlayback()).show(); vv.start();});
        card.addView(play);
      }
      items.addView(card);
      View line=new View(this); line.setBackgroundColor(0xffeadbdd); items.addView(line,new LinearLayout.LayoutParams(-1,1));
    }
  }
}