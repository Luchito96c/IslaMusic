package com.islamusic.app
import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.*
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.core.view.*
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import kotlinx.coroutines.*
import kotlin.math.abs
data class Song(val id:Long,val title:String,val artist:String,val album:String,val folder:String,val path:String,val uri:Uri,val art:Uri,val duration:Long,val added:Long)
fun Song.toMediaItem()=MediaItem.Builder().setUri(uri).setMediaId(id.toString()).setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album).setArtworkUri(art).build()).build()
object SongCache{var songs:List<Song> = emptyList()}
fun saveCache(ctx:Context,list:List<Song>){try{ctx.openFileOutput("songs.txt",Context.MODE_PRIVATE).bufferedWriter().use{w->for(s in list)w.write(listOf(s.id,s.title,s.artist,s.album,s.folder,s.path,s.uri,s.art,s.duration,s.added).joinToString("\t"){Uri.encode(it.toString())}+"\n")}}catch(e:Exception){}}
fun loadCache(ctx:Context):List<Song>{try{return ctx.openFileInput("songs.txt").bufferedReader().readLines().mapNotNull{line->val p=line.split("\t").map{Uri.decode(it)};if(p.size<10)null else Song(p[0].toLong(),p[1],p[2],p[3],p[4],p[5],Uri.parse(p[6]),Uri.parse(p[7]),p[8].toLong(),p[9].toLong())}}catch(e:Exception){return emptyList()}}
fun loadSongs(ctx:Context):List<Song>{
 val out=mutableListOf<Song>()
 val vols=if(Build.VERSION.SDK_INT>=29)MediaStore.getExternalVolumeNames(ctx) else setOf("external")
 for(v in vols){
  val col=MediaStore.Audio.Media.getContentUri(v)
  val proj=mutableListOf(MediaStore.Audio.Media._ID,MediaStore.Audio.Media.TITLE,MediaStore.Audio.Media.ARTIST,MediaStore.Audio.Media.ALBUM,MediaStore.Audio.Media.ALBUM_ID,MediaStore.Audio.Media.DURATION,MediaStore.Audio.Media.DATA,MediaStore.Audio.Media.DATE_ADDED)
  if(Build.VERSION.SDK_INT>=29)proj.add(MediaStore.Audio.Media.RELATIVE_PATH)
  try{ctx.contentResolver.query(col,proj.toTypedArray(),"${MediaStore.Audio.Media.IS_MUSIC} != 0",null,"${MediaStore.Audio.Media.TITLE} ASC")?.use{c->
   while(c.moveToNext()){
    val data=c.getString(6)?:"";val rel=if(Build.VERSION.SDK_INT>=29)c.getString(8)?:"" else ""
    val full=rel.trim('/').ifBlank{data.substringBeforeLast('/')}
    val folder=full.substringAfterLast('/').ifBlank{"Música"}
    out.add(Song(c.getLong(0),c.getString(1)?:"Sin título",c.getString(2)?:"Artista desconocido",c.getString(3)?:"Álbum desconocido",folder,full.ifBlank{folder},ContentUris.withAppendedId(col,c.getLong(0)),ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"),c.getLong(4)),c.getLong(5),c.getLong(7)))
   }}}catch(e:Exception){}
 }
 return out.distinctBy{it.uri}.sortedBy{it.title.lowercase()}
}
class MainActivity:ComponentActivity(){
 override fun onCreate(s:Bundle?){super.onCreate(s)
  WindowCompat.setDecorFitsSystemWindows(window,false)
  if(Build.VERSION.SDK_INT>=28)window.attributes.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
  WindowInsetsControllerCompat(window,window.decorView).apply{hide(WindowInsetsCompat.Type.statusBars());systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE}
  setContent{MaterialTheme(colorScheme=darkColorScheme()){App()}}
 }
}
@Composable fun Art(s:Song,modifier:Modifier){
 AsyncImage(ImageRequest.Builder(LocalContext.current).data(s.art).size(512,512).crossfade(true).build(),null,modifier,contentScale=ContentScale.Fit)
}
@Composable fun BottomBar(tab:String,onTab:(String)->Unit){
 val items=listOf(Triple("Canciones","♫","Todas"),Triple("Me gusta","★","Me gusta"),Triple("Álbumes","▦","Álbumes"),Triple("Biblioteca","☰","Biblioteca"))
 Row(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(28.dp)).background(Color.Black.copy(0.45f)).border(1.dp,Color.White.copy(0.25f),RoundedCornerShape(28.dp)).padding(vertical=8.dp),Arrangement.SpaceEvenly){
  for(item in items){
   val sel=tab==item.first
   val scale by animateFloatAsState(if(sel)1.35f else 1f,spring(Spring.DampingRatioMediumBouncy,Spring.StiffnessLow),label="i")
   Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.clickable{onTab(item.first)}.padding(horizontal=8.dp)){
    Text(item.second,fontSize=20.sp,color=if(sel)Color(0xFF29D8FF) else Color.Gray,modifier=Modifier.scale(scale))
    Text(item.third,fontSize=12.sp,color=if(sel)Color(0xFF29D8FF) else Color.Gray)
   }
  }
 }
}
@Composable fun App(){
 val ctx=LocalContext.current
 val prefs=remember{ctx.getSharedPreferences("isla",Context.MODE_PRIVATE)}
 var songs by remember{mutableStateOf(SongCache.songs.ifEmpty{loadCache(ctx)})}
 var tab by remember{mutableStateOf("Canciones")}
 var group by remember{mutableStateOf<String?>(null)}
 var query by remember{mutableStateOf("")}
 var liked by remember{mutableStateOf(prefs.getStringSet("liked",emptySet())!!.map{it.toLong()}.toSet())}
 var queue by remember{mutableStateOf<List<Song>>(emptyList())}
 var index by remember{mutableIntStateOf(-1)}
 var playing by remember{mutableStateOf(false)}
 var pos by remember{mutableLongStateOf(0L)}
 var dur by remember{mutableLongStateOf(0L)}
 var shuffle by remember{mutableStateOf(false)}
 var repeat by remember{mutableStateOf(false)}
 var showPlayer by remember{mutableStateOf(false)}
 var menuSong by remember{mutableStateOf<Song?>(null)}
 var drag by remember{mutableFloatStateOf(0f)}
 val listState=rememberLazyListState()
 val scope=rememberCoroutineScope()
 val player=remember{PlaybackService.getPlayer(ctx)}
 fun toggleLike(s:Song){liked=if(liked.contains(s.id))liked-s.id else liked+s.id;prefs.edit().putStringSet("liked",liked.map{it.toString()}.toSet()).apply()}
 fun reload(){scope.launch(Dispatchers.IO){val fresh=loadSongs(ctx);SongCache.songs=fresh;saveCache(ctx,fresh);withContext(Dispatchers.Main){songs=fresh}}}
 val notifLauncher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){}
 val permLauncher=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){reload()}
 LaunchedEffect(Unit){
  if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(ctx,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
  val perms=if(Build.VERSION.SDK_INT>=33)arrayOf(Manifest.permission.READ_MEDIA_AUDIO) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
  if(perms.any{ContextCompat.checkSelfPermission(ctx,it)!=PackageManager.PERMISSION_GRANTED})permLauncher.launch(perms) else reload()
 }
 DisposableEffect(Unit){
  val obs=object:ContentObserver(Handler(Looper.getMainLooper())){override fun onChange(self:Boolean){reload()}}
  ctx.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,true,obs)
  onDispose{ctx.contentResolver.unregisterContentObserver(obs)}
 }
 fun playAt(i:Int){
  if(queue.isEmpty())return
  index=((i%queue.size)+queue.size)%queue.size
  player.setMediaItems(queue.map{it.toMediaItem()},index,0L)
  player.prepare();player.play()
 }
 fun playFrom(list:List<Song>,i:Int){queue=list;playAt(i)}
 fun next(){if(queue.isEmpty())return;if(shuffle)playAt((queue.indices).random()) else playAt(index+1)}
 fun prev(){if(player.currentPosition>3000)player.seekTo(0) else playAt(index-1)}
 LaunchedEffect(Unit){
  while(true){
   playing=player.isPlaying
   pos=player.currentPosition.coerceAtLeast(0)
   dur=player.duration.let{if(it>0)it else queue.getOrNull(index)?.duration?:0}
   val mi=player.currentMediaItemIndex
   if(queue.isNotEmpty()&&mi in queue.indices&&mi!=index)index=mi
   if(player.playbackState==androidx.media3.common.Player.STATE_ENDED){if(repeat)playAt(index) else next()}
   delay(500)
  }
 }
 val current=queue.getOrNull(index)
 Box(Modifier.fillMaxSize()){
  Image(painterResource(R.drawable.fondo),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
  Box(Modifier.fillMaxSize().background(Color.Black.copy(0.35f)))
  if(showPlayer&&current!=null){
   val s=current
   Box(Modifier.fillMaxSize()){
    AsyncImage(ImageRequest.Builder(ctx).data(s.art).size(Size.ORIGINAL).build(),null,Modifier.fillMaxSize().blur(40.dp),contentScale=ContentScale.Crop)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(0.45f)))
    Column(Modifier.fillMaxSize().padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally){
     Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(28.dp)).pointerInput(s.id){detectHorizontalDragGestures(onDragEnd={if(drag>120)prev() else if(drag<-120)next();drag=0f}){_,d->drag+=d}},contentAlignment=Alignment.Center){Art(s,Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)))}
     Spacer(Modifier.height(16.dp));Text(s.title,fontSize=24.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
     Text(s.artist,color=Color.Gray,maxLines=1,overflow=TextOverflow.Ellipsis);Spacer(Modifier.height(10.dp))
     Slider(value=if(dur>0)pos.toFloat()/dur else 0f,onValueChange={player.seekTo((it*dur).toLong())})
     Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween){Text(fmt(pos),color=Color.Gray);Text(fmt(dur),color=Color.Gray)}
     Row(Modifier.fillMaxWidth(),Arrangement.SpaceEvenly,Alignment.CenterVertically){
      IconButton({shuffle=!shuffle}){Text("⇄",fontSize=26.sp,color=if(shuffle)Color(0xFF29D8FF) else Color.White)}
      IconButton({prev()}){Text("⏮",fontSize=34.sp)}
      IconButton({if(playing)player.pause() else player.play()},Modifier.size(76.dp).clip(CircleShape).background(Color(0xFF29D8FF))){Text(if(playing)"⏸" else "▶",fontSize=36.sp,color=Color.Black)}
      IconButton({next()}){Text("⏭",fontSize=34.sp)}
      IconButton({repeat=!repeat}){Text("↻",fontSize=28.sp,color=if(repeat)Color(0xFF29D8FF) else Color.White)}
     }
     Row(Modifier.fillMaxWidth(),Arrangement.SpaceEvenly){
      TextButton({toggleLike(s)}){Text(if(liked.contains(s.id))"★ Me gusta" else "☆ Me gusta",color=Color(0xFF29D8FF))}
      TextButton({showPlayer=false}){Text("⌄ Bajar",color=Color.White)}
     }
    }
   }
  }else{
   val shown=when(tab){"Me gusta"->songs.filter{liked.contains(it.id)};"Álbumes"->if(group==null)emptyList() else songs.filter{it.album==group};"Biblioteca"->if(group==null)emptyList() else songs.filter{it.path==group};else->songs}.filter{query.isBlank()||it.title.contains(query,true)||it.artist.contains(query,true)}
   Column(Modifier.fillMaxSize()){
    Spacer(Modifier.height(24.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically){
     Image(painterResource(R.drawable.logo),null,Modifier.size(64.dp).clip(CircleShape),contentScale=ContentScale.Crop)
     Spacer(Modifier.width(12.dp));Column{Text("Isla Music",fontSize=28.sp,fontWeight=FontWeight.Bold);Text("${songs.size} canciones",color=Color.Gray)}
     Spacer(Modifier.weight(1f));IconButton({reload()}){Text("↻",fontSize=26.sp,color=Color(0xFF29D8FF))}
    }
    if(tab=="Álbumes"&&group==null){
     val albums=songs.groupBy{it.album}.entries.sortedBy{it.key.lowercase()}
     LazyVerticalGrid(GridCells.Fixed(2),Modifier.weight(1f).padding(12.dp),contentPadding=PaddingValues(4.dp)){
      items(albums){e->Column(Modifier.padding(8.dp).clickable{group=e.key}){Art(e.value.first(),Modifier.aspectRatio(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)));Text(e.key,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold);Text("${e.value.size} canciones",color=Color.Gray,fontSize=12.sp)}}
     }
    }else if(tab=="Biblioteca"&&group==null){
     val folders=songs.groupBy{it.path}.entries.sortedBy{it.key.lowercase()}
     LazyColumn(Modifier.weight(1f)){
      items(folders){e->Row(Modifier.fillMaxWidth().clickable{group=e.key}.padding(16.dp),verticalAlignment=Alignment.CenterVertically){Text("📁",fontSize=30.sp);Spacer(Modifier.width(12.dp));Column{Text(e.value.first().folder,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis);Text(e.key,color=Color.Gray,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis);Text("${e.value.size} canciones",color=Color.Gray,fontSize=12.sp)}}}
     }
    }else{
     if(group!=null)Row(Modifier.padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){IconButton({group=null}){Text("←",fontSize=24.sp)};Text(group!!,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)}
     OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp),placeholder={Text("Buscar canción o artista")},singleLine=true,shape=RoundedCornerShape(24.dp))
     if(shown.isEmpty())Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){Text(if(songs.isEmpty())"No se encontraron canciones" else "Sin resultados",color=Color.Gray)}
     else LazyColumn(Modifier.weight(1f),state=listState){
      itemsIndexed(shown,key={_,s->s.id.toString()+s.uri}){i,s->
       val isCur=current?.id==s.id
       Row(Modifier.fillMaxWidth().clickable{playFrom(shown,i)}.padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
        Art(s,Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)));Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)){Text(s.title,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=if(isCur)FontWeight.Bold else FontWeight.Normal,color=if(isCur)Color(0xFF29D8FF) else Color.White);Text("${s.artist} • ${fmt(s.duration)}",color=Color.Gray,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)}
        IconButton({toggleLike(s)}){Text(if(liked.contains(s.id))"★" else "☆",fontSize=22.sp,color=if(liked.contains(s.id))Color(0xFF29D8FF) else Color.Gray)}
        IconButton({menuSong=s}){Text("⋮",fontSize=22.sp)}
       }
      }
     }
    }
    if(current!=null){
     val s=current
     var miniDrag by remember(s.id){mutableFloatStateOf(0f)}
     Row(Modifier.fillMaxWidth().padding(horizontal=12.dp).clip(RoundedCornerShape(24.dp)).background(Color.Black.copy(0.55f)).border(1.dp,Color.White.copy(0.25f),RoundedCornerShape(24.dp)).clickable{showPlayer=true}.pointerInput(s.id){detectHorizontalDragGestures(onDragEnd={if(miniDrag>100)prev() else if(miniDrag<-100)next();miniDrag=0f}){_,d->miniDrag+=d}}.padding(10.dp),verticalAlignment=Alignment.CenterVertically){
      Art(s,Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)));Spacer(Modifier.width(10.dp))
      Column(Modifier.weight(1f)){Text(s.title,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold);Text(s.artist,color=Color.Gray,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)}
      IconButton({prev()}){Text("⏮",fontSize=24.sp)}
      IconButton({if(playing)player.pause() else player.play()}){Text(if(playing)"⏸" else "▶",fontSize=28.sp,color=Color(0xFF29D8FF))}
      IconButton({next()}){Text("⏭",fontSize=24.sp)}
     }
    }
    BottomBar(tab){tab=it;group=null}
   }
  }
  menuSong?.let{s->
   AlertDialog(onDismissRequest={menuSong=null},title={Text(s.title,maxLines=2,overflow=TextOverflow.Ellipsis)},text={Column{
    TextButton({toggleLike(s);menuSong=null}){Text(if(liked.contains(s.id))"Quitar de Me gusta" else "Agregar a Me gusta")}
    TextButton({tab="Álbumes";group=s.album;menuSong=null}){Text("Ver álbum: ${s.album}")}
    TextButton({tab="Biblioteca";group=s.path;menuSong=null}){Text("Ver carpeta: ${s.folder}")}
    Text("Artista: ${s.artist}",color=Color.Gray);Text("Duración: ${fmt(s.duration)}",color=Color.Gray)
   }},confirmButton={TextButton({menuSong=null}){Text("Cerrar")}})
  }
 }
}
fun fmt(ms:Long):String{val sec=(ms/1000).coerceAtLeast(0);return "%d:%02d".format(sec/60,sec%60)}
