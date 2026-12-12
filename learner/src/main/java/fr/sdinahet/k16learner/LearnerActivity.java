package fr.sdinahet.k16learner;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.widget.*;
import android.view.WindowManager;
import org.json.*;
import java.lang.reflect.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public class LearnerActivity extends Activity {
 final String[] keys={"Power","Mute","Bluetooth","USB","TF","LINE IN","VOL+","VOL-","Repeat 1","Repeat 2","Rewind","Play/Pause","Fast forward","30 min","60 min","0","1","2","3","4","5","6","7","8","9","Previous","Next"};
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 JSONObject codes=new JSONObject(); TextView status; Spinner selector; Button capture,diagnose,export; volatile boolean cancelled;
 Object manager; Class<?> api;
 Object call(String name) throws Exception {return api.getMethod(name).invoke(manager);}
 void connect() throws Exception {api=Class.forName("android.irself.IrSelfLearningManager"); manager=api.getMethod("getDefault").invoke(null); if(manager==null)throw new IllegalStateException("Service absent");}
 String error(Throwable e){while(e.getCause()!=null)e=e.getCause();return e.getClass().getSimpleName()+": "+e.getMessage();}
 void show(String s){runOnUiThread(()->status.setText(s+"\nCommandes : "+codes.length()+"/27"));}
 void busy(boolean b){runOnUiThread(()->{capture.setEnabled(!b);diagnose.setEnabled(!b);export.setEnabled(!b);selector.setEnabled(!b);});}
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
 try{codes=new JSONObject(getPreferences(0).getString("codes","{}"));}catch(Exception ignored){}
 LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(24,24,24,24);ScrollView scroll=new ScrollView(this);scroll.addView(l);setContentView(scroll);
 TextView title=new TextView(this);title.setText("K16 IR Learner • Huawei");title.setTextSize(25);l.addView(title);
 status=new TextView(this);status.setTextSize(16);l.addView(status);
 diagnose=new Button(this);diagnose.setText("Tester le service Huawei");l.addView(diagnose);
 selector=new Spinner(this);selector.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,keys));l.addView(selector);
 capture=new Button(this);capture.setText("Apprendre le bouton sélectionné");l.addView(capture);
 Button stop=new Button(this);stop.setText("Annuler");l.addView(stop);stop.setOnClickListener(v->cancelled=true);
 export=new Button(this);export.setText("Exporter JSON");l.addView(export);
 diagnose.setOnClickListener(v->{busy(true);worker.execute(()->{try{connect();show("hasIrSelfLearning = "+call("hasIrSelfLearning"));}catch(Throwable e){show(error(e));}finally{busy(false);}});});
 capture.setOnClickListener(v->{String key=(String)selector.getSelectedItem();cancelled=false;busy(true);worker.execute(()->learn(key));});
 export.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"k16-ir-codes.json");startActivityForResult(i,42);});
 show("Tester le service avant la capture.");}
 void learn(String key){boolean init=false,started=false;try{connect();if(!Boolean.TRUE.equals(call("hasIrSelfLearning")))throw new IllegalStateException("Apprentissage indisponible");
 init=Boolean.TRUE.equals(call("deviceInit"));if(!init)throw new IllegalStateException("deviceInit a échoué");
 started=Boolean.TRUE.equals(call("startLearning"));if(!started)throw new IllegalStateException("startLearning a échoué");
 show("Pointer la télécommande vers le Huawei et appuyer sur "+key+(key.equals("Power")?" pendant 3 secondes":""));
 long until=android.os.SystemClock.elapsedRealtime()+10000;boolean ready=false;
 while(!cancelled && android.os.SystemClock.elapsedRealtime()<until){Thread.sleep(150);if(Boolean.TRUE.equals(call("getLearningStatus"))){ready=true;break;}}
 if(cancelled){show("Annulé");return;}if(!ready)throw new IllegalStateException("Aucune capture signalée (10 s)");
 int frequency=(Integer)call("readIRFrequency");int[] raw=(int[])call("readIRCode");
 if(frequency<=0||raw==null||raw.length==0)throw new IllegalStateException("Capture vide ou fréquence invalide : "+frequency);
 JSONObject entry=new JSONObject();entry.put("frequencyRaw",frequency);JSONArray a=new JSONArray();for(int x:raw)a.put(x);entry.put("patternRaw",a);entry.put("powerHoldRequestedMs",key.equals("Power")?3000:0);entry.put("unitsVerified",false);
 runOnUiThread(()->{try{codes.put(key,entry);getPreferences(0).edit().putString("codes",codes.toString()).apply();show(key+" : fréquence brute "+frequency+", "+raw.length+" valeurs. Unités et répétitions à vérifier.");}catch(Exception e){show(error(e));}});
 }catch(Throwable e){show(error(e));}finally{if(started)try{call("stopLearning");}catch(Exception ignored){}if(init)try{call("deviceExit");}catch(Exception ignored){}busy(false);}}
 @Override protected void onPause(){super.onPause();cancelled=true;}
 @Override protected void onDestroy(){cancelled=true;worker.shutdown();super.onDestroy();}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==42&&result==RESULT_OK&&data!=null&&data.getData()!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){JSONObject root=new JSONObject();root.put("schema",1);root.put("device",android.os.Build.MODEL);root.put("codes",codes);out.write(root.toString(2).getBytes(StandardCharsets.UTF_8));show("Export JSON terminé");}catch(Exception e){show(error(e));}}}
}
