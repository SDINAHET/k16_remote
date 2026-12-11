package fr.sdinahet.k16remote
import android.app.Activity
import android.os.*
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.*
import android.content.pm.PackageManager
import android.widget.*
import java.util.UUID

@Suppress("DEPRECATION", "MissingPermission")
class BleActivity: Activity() {
 private val handler=Handler(Looper.getMainLooper())
 private val adapter by lazy { (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter }
 private var scanner: BluetoothLeScanner?=null
 private var gatt: BluetoothGatt?=null
 private var write: BluetoothGattCharacteristic?=null
 private var ready=false
 private lateinit var log: TextView
 private lateinit var devices: LinearLayout
 private val seen=mutableSetOf<String>()
 private fun uuid(s:String)=UUID.fromString("0000$s-0000-1000-8000-00805f9b34fb")
 private fun report(s:String) { runOnUiThread { log.append("\n"+s) } }
 private val scan=object:ScanCallback(){
  override fun onScanResult(type:Int,result:ScanResult) {
   val d=result.device
   val name=result.scanRecord?.deviceName ?: d.name ?: "(sans nom)"
   if(!name.contains("K16",true) && result.scanRecord?.serviceUuids?.none { it.uuid==uuid("ae00") } != false) return
   runOnUiThread { if(seen.add(d.address)) devices.addView(Button(this@BleActivity).apply { text="$name — ${d.address}"; setOnClickListener { connect(d) } }) }
  }
  override fun onScanFailed(code:Int){report("Erreur scan : $code")}
 }
 private fun stopScan(){ try { scanner?.stopScan(scan) } catch(_:Exception){}; scanner=null }
 private fun start(){
  val perms=if(Build.VERSION.SDK_INT>=31) arrayOf("android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT") else arrayOf("android.permission.ACCESS_FINE_LOCATION")
  if(perms.any { checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED }) { requestPermissions(perms,1); return }
  try {
   if(adapter?.isEnabled!=true){report("Activer Bluetooth dans les paramètres");return}
   stopScan(); seen.clear(); devices.removeAllViews()
   scanner=adapter.bluetoothLeScanner
   if(scanner==null){report("Scanner indisponible");return}
   scanner?.startScan(scan); report("Recherche BLE K16 pendant 20 secondes")
   handler.postDelayed({stopScan();report("Recherche terminée")},20000)
  }catch(e:Exception){report("Erreur : ${e.message}")}
 }
 override fun onRequestPermissionsResult(r:Int,p:Array<out String>,g:IntArray){super.onRequestPermissionsResult(r,p,g);if(r==1 && g.isNotEmpty() && g.all{it==PackageManager.PERMISSION_GRANTED})start() else report("Autorisations refusées")}
 private fun connect(d:BluetoothDevice){stopScan();closeGatt();try{gatt=d.connectGatt(this,false,callback,BluetoothDevice.TRANSPORT_LE);report("Connexion…")}catch(e:Exception){report("Erreur : ${e.message}")}}
 private fun closeGatt(){ready=false;write=null;try{gatt?.disconnect();gatt?.close()}catch(_:Exception){};gatt=null}
 private val callback=object:BluetoothGattCallback(){
  override fun onConnectionStateChange(g:BluetoothGatt,status:Int,state:Int){
   if(state==BluetoothProfile.STATE_CONNECTED && status==0){report("Connecté, découverte des services");g.discoverServices()}else{ready=false;report("Déconnecté : $status")}
  }
  override fun onServicesDiscovered(g:BluetoothGatt,status:Int){
   report("Services : "+g.services.joinToString { it.uuid.toString() })
   val s=g.getService(uuid("ae00"));write=s?.getCharacteristic(uuid("ae01"))
   val n=s?.getCharacteristic(uuid("ae02"))
   if(write==null || n==null){report("Canal JieLi absent");return}
   val desc=n.getDescriptor(uuid("2902"))
   if(desc==null || !g.setCharacteristicNotification(n,true)){report("Notifications indisponibles");return}
   desc.value=BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
   if(!g.writeDescriptor(desc))report("Échec abonnement")
  }
  override fun onDescriptorWrite(g:BluetoothGatt,d:BluetoothGattDescriptor,status:Int){ready=status==0;report(if(ready)"Canal RCSP prêt (authentification non vérifiée)" else "Erreur abonnement : $status")}
  override fun onCharacteristicChanged(g:BluetoothGatt,c:BluetoothGattCharacteristic){report("RX : "+c.value.joinToString(" "){ "%02X".format(it.toInt() and 255) })}
  override fun onCharacteristicWrite(g:BluetoothGatt,c:BluetoothGattCharacteristic,status:Int){report("Écriture GATT : $status")}
 }
 override fun onCreate(b:Bundle?){super.onCreate(b)
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,24,24,24)}
  setContentView(ScrollView(this).apply{addView(root)})
  fun btn(s:String,f:()->Unit){root.addView(Button(this).apply{text=s;setOnClickListener{f()}})}
  root.addView(TextView(this).apply{text="K16 Bluetooth — diagnostic RCSP";textSize=23f})
  btn("Rechercher BLE_K16"){start()}
  devices=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;root.addView(this)}
  btn("Déconnecter"){stopScan();closeGatt();report("Déconnecté")}
  log=TextView(this).apply{text="Mettre le K16 en RX et fermer Bluetooth Partner.";setTextIsSelectable(true);root.addView(this)}
  btn("Copier le diagnostic"){(getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(ClipData.newPlainText("K16 BLE",log.text))}
  btn("Retour à la télécommande IR"){finish()}
 }
 override fun onDestroy(){handler.removeCallbacksAndMessages(null);stopScan();closeGatt();super.onDestroy()}
}
