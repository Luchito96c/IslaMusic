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
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import kotlinx.coroutines.*
import kotlin.math.abs
data class Song(val id:Long,val title:String,val artist:String,val album:String,val folder:String,val path:String,val uri:Uri,val art:Uri,val duration:Long,val added:Long)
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
@Composable fun MenuIcon(icon:String,color:Color,index:Int){
 val trans=rememberInfiniteTransition(label="m")
 val scale by trans.animateFloat(1f,1.18f,infiniteRepeatable(tween(650,delayMillis=index*120,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="s")
 Box(Modifier.size(52.dp).clip(CircleShape).background(color.copy(0.25f)).border(1.dp,color.copy(0.7f),CircleShape),Alignment.Center){
  Text(icon,fontSize=24.sp,modifier=Modifier.scale(scale))
 }
}
@Composable fun GlassBtn(icon:String,size:Int,onClick:()->Unit){
 Box(Modifier.size(size.dp).clip(CircleShape).background(Color.Black.copy(0.45f)).border(1.dp,Color.White.copy(0.30f),CircleShape).clickable{onClick()},Alignment.Center){
  Text(icon,color=Color.White,fontSize=(size/3).sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
 }
}
@Composable fun App(){
 val ctx=LocalContext.current
 val perm=if(Build.VERSION.SDK_INT>=33)Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
 var granted by remember{mutableStateOf(ContextCompat.checkSelfPermission(ctx,perm)==PackageManager.PERMISSION_GRANTED)}
 var songs by remember{mutableStateOf(SongCache.songs.ifEmpty{loadCache(ctx)})}
 val scope=rememberCoroutineScope()
 val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted=it}
 val notifLauncher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){}
 LaunchedEffect(Unit){if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(ctx,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);if(!granted)launcher.launch(perm)}
 LaunchedEffect(granted){if(granted){if(songs.isNotEmpty())delay(700);val l=withContext(Dispatchers.IO){loadSongs(ctx)};if(l.map{it.id}!=songs.map{it.id}){SongCache.songs=l;songs=l;withContext(Dispatchers.IO){saveCache(ctx,l)}}}}
 DisposableEffect(granted){
  if(!granted)return@DisposableEffect onDispose{}
  val obs=object:ContentObserver(Handler(Looper.getMainLooper())){override fun onChange(b:Boolean){scope.launch{val l=withContext(Dispatchers.IO){loadSongs(ctx)};SongCache.songs=l;songs=l;withContext(Dispatchers.IO){saveCache(ctx,l)}}}}
  ctx.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,true,obs)
  onDispose{ctx.contentResolver.unregisterContentObserver(obs)}
 }
 val prefs=remember{ctx.getSharedPreferences("isla",Context.MODE_PRIVATE)}
 var favs by remember{mutableStateOf(prefs.getStringSet("favs",emptySet())!!.map{it.toLong()}.toSet())}
 var plays by remember{mutableStateOf(prefs.getStringSet("plays",emptySet())!!.mapNotNull{val p=it.split(":");if(p.size==2)p[0].toLong() to p[1].toInt() else null}.toMap())}
 fun toggle(s:Song){favs=if(s.id in favs)favs-s.id else favs+s.id;prefs.edit().putStringSet("favs",favs.map{it.toString()}.toSet()).apply()}
 val player=remember{PlayerHolder.get(ctx)}
 var queue by remember{mutableStateOf<List<Song>>(emptyList())}
 var current by remember{mutableStateOf<Song?>(null)}
 var playing by remember{mutableStateOf(false)}
 var pos by remember{mutableLongStateOf(0L)}
 var shuffle by remember{mutableStateOf(false)}
 var repeat by remember{mutableStateOf(false)}
 var showPlayer by remember{mutableStateOf(false)}
 var tab by remember{mutableStateOf("Canciones")}
 var group by remember{mutableStateOf<String?>(null)}
 var query by remember{mutableStateOf("")}
 var restored by remember{mutableStateOf(false)}
 LaunchedEffect(songs){if(!restored&&songs.isNotEmpty()){restored=true;val s=songs.find{it.id==prefs.getLong("lastId",-1L)};if(s!=null&&current==null){queue=songs;current=s;pos=prefs.getLong("lastPos",0L);player.setMediaItems(songs.map{MediaItem.fromUri(it.uri)},songs.indexOf(s),pos);player.prepare();playing=false}}}
 LaunchedEffect(current){while(true){pos=player.currentPosition;playing=player.isPlaying;val i=player.currentMediaItemIndex;if(i in queue.indices)current=queue[i];current?.let{prefs.edit().putLong("lastId",it.id).putLong("lastPos",pos).apply()};delay(500)}}
 fun play(list:List<Song>,start:Song){queue=list;current=start;plays=plays+(start.id to ((plays[start.id]?:0)+1));prefs.edit().putStringSet("plays",plays.map{"${it.key}:${it.value}"}.toSet()).apply();ContextCompat.startForegroundService(ctx,Intent(ctx,PlaybackService::class.java));player.setMediaItems(list.map{MediaItem.fromUri(it.uri)},list.indexOf(start),0L);player.prepare();player.play();playing=true}
 if(!granted){Box(Modifier.fillMaxSize().background(Color.Black),Alignment.Center){Column(horizontalAlignment=Alignment.CenterHorizontally){Text("Isla Music necesita permiso",color=Color.White,modifier=Modifier.padding(24.dp));Button(onClick={launcher.launch(perm)}){Text("Dar permiso")}}};return}
 if(showPlayer&&current!=null){
  val s=current!!;var drag by remember{mutableFloatStateOf(0f)};var dragY by remember{mutableFloatStateOf(0f)}
  Box(Modifier.fillMaxSize().background(Color.Black)){
   AsyncImage(s.art,null,Modifier.fillMaxSize().blur(60.dp),contentScale=ContentScale.Crop)
   Box(Modifier.fillMaxSize().background(Color.Black.copy(0.78f)))
   Column(Modifier.fillMaxSize().offset{IntOffset(0,dragY.toInt())}.pointerInput(Unit){detectVerticalDragGestures(onDragEnd={if(dragY>180f)showPlayer=false;dragY=0f},onVerticalDrag={c,a->dragY=(dragY+a).coerceAtLeast(0f);c.consume()})}) {
    Box(Modifier.padding(start=4.dp,end=4.dp,top=8.dp).pointerInput(s.id){detectHorizontalDragGestures(onDragStart={drag=0f},onHorizontalDrag={_,a->drag+=a},onDragEnd={if(abs(drag)>90f){if(drag<0)player.seekToNextMediaItem() else player.seekToPreviousMediaItem()};drag=0f})}) {
     Art(s,Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(Color.DarkGray))
    }
    Spacer(Modifier.height(14.dp))
    Box(Modifier.fillMaxWidth().padding(horizontal=12.dp)){
     Column(Modifier.fillMaxWidth().padding(horizontal=44.dp),horizontalAlignment=Alignment.CenterHorizontally){
      Text(s.title,color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
      Text(s.artist,color=Color.LightGray,maxLines=1,textAlign=TextAlign.Center)
     }
     Text(if(s.id in favs)"★" else "☆",color=Color.White,fontSize=34.sp,modifier=Modifier.align(Alignment.CenterEnd).clickable{toggle(s)})
    }
    Spacer(Modifier.height(18.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal=24.dp),Arrangement.SpaceBetween){
     Text("↻",color=if(repeat)Color(0xFF29D8FF) else Color.Gray,fontSize=28.sp,modifier=Modifier.clickable{repeat=!repeat;player.repeatMode=if(repeat)1 else 0})
     Text("⇄",color=if(shuffle)Color(0xFF29D8FF) else Color.Gray,fontSize=28.sp,modifier=Modifier.clickable{shuffle=!shuffle;player.shuffleModeEnabled=shuffle})
    }
    Spacer(Modifier.weight(1f))
    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),Arrangement.SpaceEvenly,Alignment.CenterVertically){
     Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(0.12f)).border(1.dp,Color.White.copy(0.35f),CircleShape).clickable{player.seekTo((player.currentPosition-10000).coerceAtLeast(0))},Alignment.Center){Text("↺",color=Color.White,fontSize=28.sp,fontWeight=FontWeight.Bold)}
     Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(0.12f)).border(1.dp,Color.White.copy(0.35f),CircleShape).clickable{player.seekToPreviousMediaItem()},Alignment.Center){Text("⏮",color=Color.White,fontSize=32.sp)}
     Box(Modifier.size(72.dp).clip(CircleShape).background(Color.White.copy(0.18f)).border(1.dp,Color.White.copy(0.45f),CircleShape).clickable{if(player.isPlaying)player.pause() else {ContextCompat.startForegroundService(ctx,Intent(ctx,PlaybackService::class.java));player.play()};playing=!playing},Alignment.Center){Text(if(playing)"❚❚" else "▶",color=Color.White,fontSize=36.sp,fontWeight=FontWeight.Bold)}
     Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(0.12f)).border(1.dp,Color.White.copy(0.35f),CircleShape).clickable{player.seekToNextMediaItem()},Alignment.Center){Text("⏭",color=Color.White,fontSize=32.sp)}
     Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(0.12f)).border(1.dp,Color.White.copy(0.35f),CircleShape).clickable{player.seekTo(player.currentPosition+15000)},Alignment.Center){Text("↻",color=Color.White,fontSize=28.sp,fontWeight=FontWeight.Bold)}
    }
    Spacer(Modifier.height(18.dp))
    Column(Modifier.padding(horizontal=24.dp)){
     val frac=if(s.duration>0)(pos.toFloat()/s.duration).coerceIn(0f,1f) else 0f
     Row(Modifier.fillMaxWidth().height(64.dp).pointerInput(s.id){detectTapGestures{off->player.seekTo(((off.x/size.width).coerceIn(0f,1f)*s.duration).toLong())}},Arrangement.SpaceBetween,Alignment.CenterVertically){
      for(i in 0 until 48){
        val heights=listOf(14,28,42,30,18,34,52,38,22,16,30,46,56,40,24,18,32,48,36,20,14,28,44,54,42,26,18,34,50,38,22,16,30,46,40,24,18,36,52,34,20,14,28,42,30,18,24,12)
        val h=heights[i]
       Box(Modifier.width(4.dp).height(h.dp).clip(RoundedCornerShape(2.dp)).background(if(i/48f<=frac)Color.White else Color.Gray.copy(0.6f)))
      }
     }
     Row(Modifier.fillMaxWidth()){Text(fmt(pos),color=Color.White,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text(fmt(s.duration),color=Color.White,fontWeight=FontWeight.Bold)}
    }
    Spacer(Modifier.height(14.dp))
    val nextSong=queue.getOrNull(queue.indexOf(s)+1)
    Text(if(nextSong!=null)"Siguiente: ${nextSong.title} - ${nextSong.artist}" else "Siguiente: -",color=Color.LightGray,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth().padding(horizontal=24.dp))
    Spacer(Modifier.weight(1f))
    BottomBar(tab){tab=it;group=null;showPlayer=false}
   }
  }
  return
 }
  val shown=when{
  group!=null&&tab=="Álbumes"->songs.filter{it.album==group}
  group!=null&&group!!.startsWith("Carpeta:")->songs.filter{it.folder==group!!.removePrefix("Carpeta:")}
  group!=null&&group!!.startsWith("Artista:")->songs.filter{it.artist==group!!.removePrefix("Artista:")}
  group=="Recientes"->songs.sortedByDescending{it.added}.take(50)
  group=="Más escuchadas"->songs.filter{(plays[it.id]?:0)>0}.sortedByDescending{plays[it.id]?:0}
  tab=="Me gusta"->songs.filter{it.id in favs}
  else->songs
 }.filter{query.isBlank()||it.title.contains(query,true)||it.artist.contains(query,true)}
 Box(Modifier.fillMaxSize().background(Color.Black)){
  Column(Modifier.fillMaxSize()){
   Row(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,top=10.dp),verticalAlignment=Alignment.CenterVertically){
    Column(Modifier.weight(1f)){
     Text(group?.substringAfter(":")?:tab,color=Color.White,fontSize=28.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
     Text("${shown.size} canciones",color=Color.LightGray,fontSize=13.sp)
    }
    if(group!=null)GlassBtn("←",46){group=null}
    Spacer(Modifier.width(8.dp))
    Image(painterResource(R.drawable.islamusic),null,Modifier.size(52.dp).clip(CircleShape),contentScale=ContentScale.Crop)
   }
   Spacer(Modifier.height(10.dp))
   OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(horizontal=16.dp),placeholder={Text("Buscar canción o artista",color=Color.Gray)},singleLine=true,shape=RoundedCornerShape(24.dp),colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedBorderColor=Color(0xFF29D8FF),unfocusedBorderColor=Color.White.copy(0.4f),focusedContainerColor=Color.Black.copy(0.45f),unfocusedContainerColor=Color.Black.copy(0.45f)))
   Spacer(Modifier.height(8.dp))
   Box(Modifier.weight(1f)){
    when{
     tab=="Álbumes"&&group==null->{
      val albums=songs.groupBy{it.album}.entries.sortedBy{it.key.lowercase()}
      LazyVerticalGrid(GridCells.Fixed(2),Modifier.fillMaxSize().padding(horizontal=12.dp),contentPadding=PaddingValues(4.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
       items(albums){e->
        Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.DarkGray.copy(0.45f)).clickable{group=e.key}.padding(8.dp)){
         Art(e.value.first(),Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.DarkGray))
         Spacer(Modifier.height(6.dp))
         Text(e.key,color=Color.White,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
         Text("${e.value.size} canciones",color=Color.LightGray,fontSize=12.sp)
        }
       }
      }
     }
     tab=="Biblioteca"&&group==null->{
      val folders=songs.groupBy{it.folder}.entries.sortedBy{it.key.lowercase()}
      val artists=songs.groupBy{it.artist}.entries.sortedBy{it.key.lowercase()}
      LazyColumn(Modifier.fillMaxSize().padding(horizontal=16.dp)){
       item{
        MenuRow("🕒","Recientes","Agregadas hace poco",Color(0xFF29D8FF),0){group="Recientes"}
        MenuRow("🔥","Más escuchadas","Tus favoritas de siempre",Color(0xFFFF7043),1){group="Más escuchadas"}
        MenuRow("★","Me gusta","${favs.size} canciones",Color(0xFFFFCA28),2){tab="Me gusta"}
        Spacer(Modifier.height(14.dp))
        Text("Carpetas",color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
       }
       items(folders){e->MenuRow("📁",e.key,"${e.value.size} canciones",Color(0xFF66BB6A),3,e.value.first()){group="Carpeta:"+e.key}}
       item{Spacer(Modifier.height(14.dp));Text("Artistas",color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(6.dp))}
       items(artists){e->MenuRow("🎤",e.key,"${e.value.size} canciones",Color(0xFFAB47BC),4){group="Artista:"+e.key}}
      }
     }
     shown.isEmpty()->Box(Modifier.fillMaxSize(),Alignment.Center){Text("No hay canciones aquí",color=Color.White)}
     else->LazyColumn(Modifier.fillMaxSize().padding(horizontal=12.dp)){
      items(shown,key={it.id}){s->
       SongRow(s,s.id in favs,current?.id==s.id,{play(shown,s);showPlayer=true},{toggle(s)})
      }
     }
    }
   }
   if(current!=null){
    val s=current!!
    Row(Modifier.fillMaxWidth().padding(horizontal=12.dp).clip(RoundedCornerShape(20.dp)).background(Color.DarkGray.copy(0.55f)).border(1.dp,Color.White.copy(0.25f),RoundedCornerShape(20.dp)).clickable{showPlayer=true}.padding(8.dp),verticalAlignment=Alignment.CenterVertically){
     Art(s,Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Color.DarkGray))
     Spacer(Modifier.width(10.dp))
     Column(Modifier.weight(1f)){
      Text(s.title,color=Color.White,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
      Text(s.artist,color=Color.LightGray,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
     }
     GlassBtn(if(playing)"❚❚" else "▶",48){if(player.isPlaying)player.pause() else {ContextCompat.startForegroundService(ctx,Intent(ctx,PlaybackService::class.java));player.play()};playing=!playing}
     Spacer(Modifier.width(8.dp))
     GlassBtn("⏭",48){player.seekToNextMediaItem()}
    }
   }
   BottomBar(tab){tab=it;group=null}
  }
 }
}
@Composable fun SongRow(s:Song,fav:Boolean,isCurrent:Boolean,onClick:()->Unit,onFav:()->Unit){
 Row(Modifier.fillMaxWidth().padding(vertical=4.dp).clip(RoundedCornerShape(16.dp)).background(if(isCurrent)Color(0xFF29D8FF).copy(0.22f) else Color.DarkGray.copy(0.40f)).clickable{onClick()}.padding(8.dp),verticalAlignment=Alignment.CenterVertically){
  Art(s,Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Color.DarkGray))
  Spacer(Modifier.width(12.dp))
  Column(Modifier.weight(1f)){
   Text(s.title,color=Color.White,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
   Text(s.artist,color=Color.LightGray,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
  }
  Text(fmt(s.duration),color=Color.LightGray,fontSize=12.sp)
  Spacer(Modifier.width(6.dp))
  Text(if(fav)"★" else "☆",color=if(fav)Color(0xFFFFCA28) else Color.White,fontSize=26.sp,modifier=Modifier.clickable{onFav()}.padding(4.dp))
 }
}
@Composable fun MenuRow(icon:String,title:String,sub:String,color:Color,index:Int,song:Song?=null,onClick:()->Unit){
 Row(Modifier.fillMaxWidth().padding(vertical=4.dp).clip(RoundedCornerShape(18.dp)).background(Color.DarkGray.copy(0.40f)).clickable{onClick()}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
  if(song!=null)Art(song,Modifier.size(52.dp).clip(CircleShape).background(Color.DarkGray)) else MenuIcon(icon,color,index)
  Spacer(Modifier.width(14.dp))
  Column(Modifier.weight(1f)){
   Text(title,color=Color.White,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
   Text(sub,color=Color.LightGray,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
  }
  Text("›",color=Color.White,fontSize=28.sp)
 }
}
fun fmt(ms:Long):String{
 val sec=(ms/1000).coerceAtLeast(0)
 return "%d:%02d".format(sec/60,sec%60)
}
object PlayerHolder{
 private var p:ExoPlayer?=null
 fun get(ctx:Context):ExoPlayer{
  if(p==null)p=ExoPlayer.Builder(ctx.applicationContext).setWakeMode(C.WAKE_MODE_LOCAL).build()
  try{ctx.startService(Intent(ctx,PlaybackService::class.java))}catch(e:Exception){}
  return p!!
 }
}
