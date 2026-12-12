package com.gymtracker.app.feature.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymtracker.app.domain.model.*
import com.gymtracker.app.ui.theme.GymTrackerColors
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun ProgressScreen(state: AnalyticsUiState, onPeriod: (AnalyticsPeriod)->Unit, onExercise: ()->Unit, onRecords: ()->Unit, onRecord:(UUID)->Unit,
                   onCardio: ()->Unit, onWarmup: ()->Unit, onBodyweight: ()->Unit, onWorkout: (UUID)->Unit) {
    val totals = state.training?.totals
    val weeks = state.training?.weeks.orEmpty()
    var selectedWeek by remember { mutableStateOf<LocalDate?>(null) }
    var workload by remember { mutableStateOf(0) }
    val values = when(workload) {
        0 -> weeks.map { it.completedSets.toDouble() }
        1 -> weeks.map { it.repetitions?.toDouble() ?: Double.NaN }
        else -> weeks.map { it.externalLoadVolumeKgReps ?: Double.NaN }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal=18.dp), verticalArrangement=Arrangement.spacedBy(14.dp), contentPadding=PaddingValues(top=16.dp,bottom=28.dp)) {
        item { Text("Progress", style=MaterialTheme.typography.headlineSmall) }
        item { PeriodSelector(state.period, onPeriod) }
        item {
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Kpi("Workouts", totals?.completedWorkouts?.toString() ?: "—", Modifier.weight(1f))
                    Kpi("Training time", totals?.totalTrainingSeconds?.let(::durationShort) ?: "—", Modifier.weight(1f))
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Kpi("Completed sets", totals?.completedSets?.toString() ?: "—", Modifier.weight(1f))
                    Kpi("Repetitions", totals?.totalRepetitions?.toString() ?: "—", Modifier.weight(1f))
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Kpi("Cardio time", state.cardio?.totalDurationSeconds?.let(::durationShort) ?: "—", Modifier.weight(1f))
                    Kpi("Avg duration", totals?.takeIf{it.completedWorkouts>0}?.averageSessionSeconds?.toLong()?.let(::durationShort) ?: "—", Modifier.weight(1f))
                }
            }
        }
        item {
            AnalyticsCard(title="Workout frequency", subtitle="Completed workouts per week") {
                val frequency = state.consistency?.completedWorkoutsByWeek.orEmpty().toSortedMap().filterKeys { state.period == AnalyticsPeriod.ALL_TIME || state.period.range(LocalDate.now()).contains(it) }.entries.toList().takeLast(if(state.period==AnalyticsPeriod.YEAR) 52 else 12)
                val qualifying = frequency.count { it.value >= 3 }
                Text("$qualifying ${if(qualifying==1) "week" else "weeks"} met the 3 workout target", style=MaterialTheme.typography.bodySmall,color=GymTrackerColors.secondaryText)
                if (frequency.isEmpty()) EmptyText("Complete workouts to see your weekly frequency.") else {
                    BarChart(frequency.map { it.value.toDouble() }, frequency.map { it.key.format(DateTimeFormatter.ofPattern("MMM d")) }, 3.0) { i -> selectedWeek=frequency.getOrNull(i)?.key }
                    selectedWeek?.let { date -> Text("Week of ${date.format(DateTimeFormatter.ofPattern("MMM d"))}: ${state.consistency?.completedWorkoutsByWeek?.get(date) ?: 0} workouts", style=MaterialTheme.typography.bodySmall) }
                }
            }
        }
        item {
            AnalyticsCard(title="Training workload", subtitle="Weekly totals") {
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    listOf("Sets","Reps","Volume").forEachIndexed { index, label -> FilterChip(selected=workload==index,onClick={workload=index},label={Text(label)}) }
                }
                if(values.isEmpty()) EmptyText("Workload history will appear after completed workouts.") else BarChart(values, weeks.map { it.weekStart.format(DateTimeFormatter.ofPattern("MMM d")) })
            }
        }
        item { SectionAction("Exercise progression", "Browse exercises with recorded history", onExercise) }
        item {
            AnalyticsCard(title="Personal records", subtitle="Recent milestones") {
                if(state.records.isEmpty()) EmptyText("Personal records will appear as you build training history.") else state.records.take(4).forEach { record ->
                    RecordRow(record, onClick={ onRecord(record.exerciseId) })
                }
                TextButton(onClick=onRecords) { Text("View all records") }
            }
        }
        item {
            AnalyticsCard(title="Recent activity") {
                if(state.recent.isEmpty()) EmptyText("Completed workouts will show here.") else state.recent.forEach { session ->
                    val end=session.completedAt
                    val seconds=if(end==null) 0 else Duration.between(session.startedAt,end).seconds.coerceAtLeast(0)
                    Text("${session.name ?: "Workout"}  ·  ${end?.atZone(ZoneId.systemDefault())?.format(DateTimeFormatter.ofPattern("MMM d")) ?: "—"}  ·  ${durationShort(seconds)}", Modifier.fillMaxWidth().clickable { onWorkout(session.id) }.padding(vertical=8.dp))
                }
            }
        }
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick=onCardio, modifier=Modifier.weight(1f)){Text("Cardio")}; OutlinedButton(onClick=onWarmup, modifier=Modifier.weight(1f)){Text("Warm-up")}; OutlinedButton(onClick=onBodyweight, modifier=Modifier.weight(1f)){Text("Bodyweight")} } }
    }
}

@Composable private fun PeriodSelector(value: AnalyticsPeriod, onSelect:(AnalyticsPeriod)->Unit) {
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp), modifier=Modifier.fillMaxWidth()) {
        listOf(AnalyticsPeriod.WEEK to "Week", AnalyticsPeriod.MONTH to "Month", AnalyticsPeriod.YEAR to "Year", AnalyticsPeriod.ALL_TIME to "All").forEach { (period,label) ->
            FilterChip(selected=value==period,onClick={onSelect(period)},label={Text(label)}, modifier=Modifier.weight(1f))
        }
    }
}

@Composable private fun Kpi(label:String,value:String,modifier:Modifier=Modifier) {
    Card(modifier, colors=CardDefaults.cardColors(containerColor=GymTrackerColors.surface), shape=RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text(value, style=MaterialTheme.typography.titleLarge, color=GymTrackerColors.accent)
            Text(label, style=MaterialTheme.typography.labelMedium, color=GymTrackerColors.secondaryText)
        }
    }
}

@Composable private fun AnalyticsCard(title:String, subtitle:String?=null, content:@Composable ColumnScope.()->Unit) {
    Card(colors=CardDefaults.cardColors(containerColor=GymTrackerColors.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Text(title, style=MaterialTheme.typography.titleMedium)
            subtitle?.let { Text(it, style=MaterialTheme.typography.bodySmall,color=GymTrackerColors.secondaryText) }
            content()
        }
    }
}

@Composable private fun EmptyText(text:String) { Text(text, style=MaterialTheme.typography.bodyMedium,color=GymTrackerColors.secondaryText,modifier=Modifier.padding(vertical=8.dp)) }

@Composable private fun SectionAction(title:String, detail:String, onClick:()->Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick=onClick), colors=CardDefaults.cardColors(containerColor=GymTrackerColors.elevatedSurface)) {
        Column(Modifier.padding(16.dp)) { Text(title,style=MaterialTheme.typography.titleMedium); Text(detail,style=MaterialTheme.typography.bodySmall,color=GymTrackerColors.secondaryText) }
    }
}

@Composable private fun BarChart(values:List<Double>, labels:List<String>, target:Double?=null, onSelect:(Int)->Unit={}) {
    if(values.isEmpty()) return
    val max=(values.filter { it.isFinite() }.maxOrNull() ?: 1.0).coerceAtLeast(target ?: 0.0).coerceAtLeast(1.0)
    var selected by remember(values) { mutableIntStateOf(-1) }
    Canvas(Modifier.fillMaxWidth().height(116.dp).pointerInput(values) {
        detectTapGestures { point -> val index=(point.x/size.width*values.size).toInt().coerceIn(values.indices); selected=index; onSelect(index) }
    }) {
        val step=size.width/values.size
        val baseline=size.height-8.dp.toPx()
        values.forEachIndexed { i,v ->
            if (!v.isFinite()) return@forEachIndexed
            val top=baseline-((v/max).toFloat())*(size.height-16.dp.toPx())
            drawLine(if(target!=null && v>=target) GymTrackerColors.success else GymTrackerColors.accent, Offset.Zero.copy(x=step*i+step/2,y=baseline),Offset.Zero.copy(x=step*i+step/2,y=top),strokeWidth=(step*.48f).coerceAtLeast(3f),cap=StrokeCap.Round)
        }
        target?.let { t -> val y=baseline-((t/max).toFloat())*(size.height-16.dp.toPx()); drawLine(GymTrackerColors.secondaryText,Offset.Zero.copy(y=y),Offset.Zero.copy(x=size.width,y=y),strokeWidth=1.dp.toPx()) }
    }
    if (selected in labels.indices) Text("${labels[selected]} · ${if(values[selected].isFinite()) values[selected].roundToInt() else "Unavailable"}",style=MaterialTheme.typography.labelMedium,color=GymTrackerColors.accent)
}

@Composable private fun LineChart(values:List<Double>,labels:List<String>) {
    if(values.isEmpty()) return
    val finite=values.filter{it.isFinite()}; if(finite.isEmpty()){EmptyText("Measurements unavailable.");return}
    val min=finite.minOrNull()!!; val spread=(finite.maxOrNull()!!-min).coerceAtLeast(1.0)
    var selected by remember(values){mutableIntStateOf(-1)}
    Canvas(Modifier.fillMaxWidth().height(132.dp).pointerInput(values) { detectTapGestures { point -> selected=(point.x/size.width*values.size).toInt().coerceIn(values.indices) } }) {
        val xStep=if(values.size<=1) size.width else size.width/(values.size-1)
        val topInset=10.dp.toPx();val chartHeight=size.height-20.dp.toPx()
        var previous:Offset?=null
        values.forEachIndexed { index,value ->
            if(value.isFinite()) {
                val x=if(values.size<=1)size.width/2 else index*xStep
                val y=size.height-10.dp.toPx()-(((value-min)/spread).toFloat()*chartHeight)
                val point=Offset.Zero.copy(x=x,y=y)
                previous?.let { drawLine(GymTrackerColors.accent,it,point,strokeWidth=2.dp.toPx(),cap=StrokeCap.Round) }
                drawCircle(GymTrackerColors.accent,radius=3.5.dp.toPx(),center=point)
                previous=point
            } else previous=null
        }
    }
    if(selected in labels.indices) Text("${labels[selected]} · ${if(values[selected].isFinite()) fmt(values[selected]) else "Unavailable"}",style=MaterialTheme.typography.labelMedium,color=GymTrackerColors.accent)
}

@Composable private fun RecordRow(record:PersonalRecord,onClick:()->Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(vertical=6.dp)) {
        Text(record.exerciseName,style=MaterialTheme.typography.titleSmall)
        Text("${record.executionVariant?.name?.lowercase()?.replace('_',' ')?.let { "$it · " }.orEmpty()}${recordLabel(record.type)} · ${recordValue(record)} · ${record.achievedAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}",style=MaterialTheme.typography.bodySmall,color=GymTrackerColors.secondaryText)
    }
}

private fun recordLabel(type:PersonalRecordType)=when(type){PersonalRecordType.MAXIMUM_EXTERNAL_WEIGHT->"Max weight";PersonalRecordType.MAXIMUM_ADDED_WEIGHT->"Added weight";PersonalRecordType.MAXIMUM_REPETITIONS_PER_SET->"Best set";PersonalRecordType.ESTIMATED_ONE_REP_MAX->"Estimated 1RM";PersonalRecordType.HIGHEST_SESSION_VOLUME->"Session volume";PersonalRecordType.HIGHEST_TOTAL_REPETITIONS->"Total reps";PersonalRecordType.LONGEST_HOLD->"Longest hold"}
private fun recordValue(record:PersonalRecord)=when(record.type){PersonalRecordType.MAXIMUM_EXTERNAL_WEIGHT,PersonalRecordType.MAXIMUM_ADDED_WEIGHT,PersonalRecordType.ESTIMATED_ONE_REP_MAX->"${fmt(record.value)} kg";PersonalRecordType.LONGEST_HOLD->durationShort(record.value.toLong());PersonalRecordType.HIGHEST_SESSION_VOLUME->"${fmt(record.value)} kg·reps";else->"${record.value.roundToInt()} reps"}
private fun fmt(n:Double)=if(n%1.0==0.0)n.toInt().toString() else "%.1f".format(n)
private fun durationShort(seconds:Long)=if(seconds>=3600) "${seconds/3600}h ${(seconds%3600)/60}m" else "${seconds/60}m"

@Composable
fun ExerciseListScreen(state:AnalyticsUiState, onExercise:(UUID)->Unit, onBack:()->Unit) {
    var query by remember { mutableStateOf("") }; var category by remember { mutableStateOf<String?>(null) }
    val categories=state.categories.associate { it.id to it.name }
    val filtered=state.exercises.filter { it.id in state.histories && it.name.contains(query,true) && (category==null || categories[it.categoryId]==category) }
    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Header("Exercise progression",onBack)
        OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text("Search exercises")},singleLine=true)
        LazyRow(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            item { FilterChip(selected=category==null,onClick={category=null},label={Text("All")}) }
            items(categories.values.distinct()) { name -> FilterChip(selected=category==name,onClick={category=if(category==name)null else name},label={Text(name)}) }
        }
        if(filtered.isEmpty()) EmptyText("No exercise history matches this filter yet.") else LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            items(filtered,key={it.id.toString()}) { exercise ->
                val history=state.histories[exercise.id]!!
                Card(Modifier.fillMaxWidth().clickable{onExercise(exercise.id)}, colors=CardDefaults.cardColors(containerColor=GymTrackerColors.surface)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(exercise.name,style=MaterialTheme.typography.titleMedium)
                        Text("${categories[exercise.categoryId] ?: "Exercise"} · ${history.workouts.lastOrNull()?.let { it.completedAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d")) } ?: ""}",style=MaterialTheme.typography.bodySmall,color=GymTrackerColors.secondaryText)
                        Text(performanceSummary(history),style=MaterialTheme.typography.bodySmall,color=GymTrackerColors.accent)
                    }
                }
            }
        }
    }
}

private fun performanceSummary(history:ExercisePerformanceHistory):String {
    val variants=history.workouts.groupBy { it.executionVariant }
    if (variants.size > 1) return variants.entries.joinToString(" · ") { (variant, workouts) ->
        val best = workouts.flatMap { it.sets }.mapNotNull { it.repetitions }.maxOrNull()?.let { "$it reps" } ?: "—"
        "${variant?.name?.lowercase()?.replace('_',' ') ?: "other"}: $best"
    }
    val sets=history.workouts.flatMap{it.sets}
    return when(history.profile){
        ExerciseMetricProfile.WEIGHTED_STRENGTH->"Best ${sets.mapNotNull{it.externalWeightKg}.maxOrNull()?.let{"${fmt(it)} kg"} ?: "—"} · ${history.workouts.size} workouts"
        ExerciseMetricProfile.ISOMETRIC->"Longest ${sets.mapNotNull{it.holdDurationSeconds}.maxOrNull()?.let{durationShort(it.toLong())} ?: "—"} · ${history.workouts.size} workouts"
        else->"Best ${sets.mapNotNull{it.repetitions}.maxOrNull()?.let{"$it reps"} ?: "—"} · ${history.workouts.size} workouts"
    }
}

private fun chartTitle(profile:ExerciseMetricProfile)=when(profile){
    ExerciseMetricProfile.WEIGHTED_STRENGTH->"Estimated 1RM progression"
    ExerciseMetricProfile.ISOMETRIC,ExerciseMetricProfile.REP_AND_ISOMETRIC->"Hold duration progression"
    else->"Best repetitions progression"
}
private fun chartSubtitle(profile:ExerciseMetricProfile)=when(profile){
    ExerciseMetricProfile.WEIGHTED_STRENGTH->"Estimated kg from recorded external load and repetitions"
    ExerciseMetricProfile.ISOMETRIC,ExerciseMetricProfile.REP_AND_ISOMETRIC->"Best hold per workout"
    else->"Best set per workout"
}

@Composable
fun ExerciseDetailScreen(history:ExercisePerformanceHistory?, category:String, records:List<PersonalRecord>, onBack:()->Unit) {
    if(history==null) { Column(Modifier.padding(18.dp)){Header("Exercise",onBack);EmptyText("No recorded history for this exercise.")}; return }
    var period by remember { mutableStateOf(AnalyticsPeriod.ALL_TIME) }
    val variants = history.workouts.map { it.executionVariant }.distinct()
    var selectedVariant by remember(history.exerciseId) { mutableStateOf(history.workouts.lastOrNull()?.executionVariant) }
    val selectedVariantLabel = selectedVariant?.name?.lowercase()?.replace('_',' ') ?: "Other / unspecified"
    val today=LocalDate.now()
    val visibleWorkouts=history.workouts.filter{it.executionVariant==selectedVariant && (period==AnalyticsPeriod.ALL_TIME || period.range(today).contains(it.completedAt.atZone(ZoneId.systemDefault()).toLocalDate()))}
    val sets=visibleWorkouts.mapNotNull { workout -> workout.bestSet?.let { workout.completedAt to it } }
    val chartPoints=sets.mapNotNull { (date,set) ->
        val value=when(history.profile){ExerciseMetricProfile.WEIGHTED_STRENGTH->set.estimatedOneRepMaxKg;ExerciseMetricProfile.ISOMETRIC->set.holdDurationSeconds?.toDouble();else->set.repetitions?.toDouble()}
        value?.let{date to it}
    }
    val series=chartPoints.map{it.second}
    LazyColumn(Modifier.fillMaxSize().padding(horizontal=18.dp),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(top=14.dp,bottom=25.dp)) {
        item { Header(history.exerciseName,onBack); Text("$category · ${history.profile.name.lowercase().replace('_',' ')}",color=GymTrackerColors.secondaryText) }
        if (variants.size > 1) item {
            Text("Execution variant", style=MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                items(variants, key={it?.name ?: "unspecified"}) { variant ->
                    FilterChip(selected=selectedVariant==variant,onClick={selectedVariant=variant},label={Text(variant?.name?.lowercase()?.replace('_',' ') ?: "Other")})
                }
            }
        }
        item { PeriodSelector(period){period=it} }
        item { Text("Last performed: ${visibleWorkouts.lastOrNull()?.completedAt?.atZone(ZoneId.systemDefault())?.format(DateTimeFormatter.ofPattern("MMM d, yyyy")) ?: "No performance in this range"}",style=MaterialTheme.typography.bodySmall,color=GymTrackerColors.secondaryText) }
        item { AnalyticsCard("${chartTitle(history.profile)} · $selectedVariantLabel",chartSubtitle(history.profile)) { if(series.isEmpty()) EmptyText("No comparable performance measurements yet.") else LineChart(series,chartPoints.map{it.first.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d"))}) } }
        item {
            val comparable=visibleWorkouts.mapNotNull { workout -> workout.bestSet?.let { set ->
                val value=when(history.profile){ExerciseMetricProfile.WEIGHTED_STRENGTH->set.estimatedOneRepMaxKg;ExerciseMetricProfile.ISOMETRIC->set.holdDurationSeconds?.toDouble();else->set.repetitions?.toDouble()}
                value?.let{it to workout.completedAt}
            } }
            if(comparable.size>=2) {
                val change=comparable.last().first-comparable[comparable.lastIndex-1].first
                val unit=when(history.profile){ExerciseMetricProfile.WEIGHTED_STRENGTH->"kg estimated 1RM";ExerciseMetricProfile.ISOMETRIC->"seconds";else->"repetitions"}
                AnalyticsCard("Previous performance") { Text("${if(change>0)"Increased" else if(change<0)"Decreased" else "Unchanged"} by ${fmt(kotlin.math.abs(change))} $unit",color=if(change>=0)GymTrackerColors.accent else GymTrackerColors.secondaryText) }
            }
        }
        item { AnalyticsCard("Personal records · $selectedVariantLabel") { val matches=records.filter{it.exerciseId==history.exerciseId && it.executionVariant==selectedVariant}; if(matches.isEmpty()) EmptyText("No personal records yet.") else matches.forEach{RecordRow(it,{})} } }
        item { Text("Workout history",style=MaterialTheme.typography.titleMedium) }
        if(visibleWorkouts.isEmpty()) item{EmptyText("No workout history in this range.")} else items(visibleWorkouts.reversed(),key={it.sessionId.toString()}) { workout ->
            AnalyticsCard("${workout.completedAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, yyyy"))} · $selectedVariantLabel",workout.workoutName ?: "Workout") {
                Text("${workout.sets.size} completed sets${workout.totalRepetitions?.let{" · $it reps"} ?: ""}")
                workout.bestSet?.let { best -> Text("Best set: ${best.repetitions?.let{"$it reps"} ?: ""}${best.externalWeightKg?.let{" · ${fmt(it)} kg"} ?: ""}${best.holdDurationSeconds?.let{" · ${durationShort(it.toLong())}"} ?: ""}") }
                workout.externalLoadVolumeKgReps?.let{Text("External load volume: ${fmt(it)} kg·reps")}
                workout.addedWeightVolumeKgReps?.let{Text("Added weight volume: ${fmt(it)} kg·reps")}
            }
        }
    }
}

@Composable
fun PersonalRecordsScreen(records:List<PersonalRecord>, onBack:()->Unit, onExercise:(UUID)->Unit) {
    var query by remember { mutableStateOf("") }; var type by remember { mutableStateOf<PersonalRecordType?>(null) }; var period by remember { mutableStateOf(AnalyticsPeriod.ALL_TIME) }
    val today=LocalDate.now()
    val shown=records.filter{(query.isBlank()||it.exerciseName.contains(query,true)) && (type==null||it.type==type) && (period==AnalyticsPeriod.ALL_TIME || period.range(today).contains(it.achievedAt.atZone(ZoneId.systemDefault()).toLocalDate()))}
    Column(Modifier.fillMaxSize().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Header("Personal records",onBack)
        OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),label={Text("Filter by exercise")},singleLine=true)
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) { listOf(AnalyticsPeriod.WEEK to "Week",AnalyticsPeriod.MONTH to "Month",AnalyticsPeriod.YEAR to "Year",AnalyticsPeriod.ALL_TIME to "All").forEach{(p,label)->FilterChip(selected=period==p,onClick={period=p},label={Text(label)})} }
        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){ FilterChip(selected=type==null,onClick={type=null},label={Text("All")}); PersonalRecordType.entries.take(4).forEach{t->FilterChip(selected=type==t,onClick={type=if(type==t)null else t},label={Text(recordLabel(t))})} }
        if(shown.isEmpty()) EmptyText("No personal records match this filter.") else LazyColumn { items(shown,key={"${it.exerciseId}-${it.executionVariant}-${it.type}"}) { record -> Card(Modifier.fillMaxWidth().padding(bottom=8.dp).clickable{onExercise(record.exerciseId)},colors=CardDefaults.cardColors(containerColor=GymTrackerColors.surface)){ Column(Modifier.padding(14.dp)){RecordRow(record){onExercise(record.exerciseId)};Text("Workout: ${record.workoutName ?: "Workout"}",style=MaterialTheme.typography.bodySmall,color=GymTrackerColors.secondaryText)} } } }
    }
}

@Composable
fun CardioScreen(stats:CardioStatistics?,period:AnalyticsPeriod,onPeriod:(AnalyticsPeriod)->Unit,onBack:()->Unit) {
    var selected by remember{mutableStateOf<CardioActivityType?>(null)}
    val durations=stats?.durationByActivitySeconds.orEmpty()
    Column(Modifier.fillMaxSize().padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Header("Cardio analytics",onBack)
        PeriodSelector(period,onPeriod)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){ Kpi("Total time",stats?.totalDurationSeconds?.let(::durationShort)?:"—",Modifier.weight(1f)); Kpi("Entries",stats?.sessionCount?.toString()?:"—",Modifier.weight(1f)) }
        Kpi("Average duration",stats?.takeIf{it.sessionCount>0}?.averageDurationSeconds?.toLong()?.let(::durationShort)?:"—")
        AnalyticsCard("Activity breakdown") { Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){FilterChip(selected=selected==null,onClick={selected=null},label={Text("All")}); CardioActivityType.entries.forEach{t->FilterChip(selected=selected==t,onClick={selected=if(selected==t)null else t},label={Text(t.displayName)})} }; val shown=durations.filterKeys{selected==null||it==selected}; if(shown.isEmpty())EmptyText("No cardio entries in this period.") else shown.forEach{(kind,seconds)->Text("${kind.displayName} · ${durationShort(seconds)}")} }
        AnalyticsCard("Recorded measurements") { Text("Distance: ${stats?.totalDistanceMeters?.let{"${fmt(it/1000)} km"} ?: "Unavailable"}"); Text("Average heart rate: ${stats?.averageHeartRateBpm?.let{"${it.roundToInt()} bpm"} ?: "Unavailable"}") }
    }
}

@Composable fun WarmupScreen(stats:WarmupStatistics?,period:AnalyticsPeriod,onPeriod:(AnalyticsPeriod)->Unit,onBack:()->Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Header("Warm-up analytics",onBack);PeriodSelector(period,onPeriod);Kpi("Total hold time",stats?.totalHoldSeconds?.let(::durationShort)?:"—");Kpi("Longest hold",stats?.bestSingleHoldSeconds?.let{durationShort(it.toLong())}?:"—");AnalyticsCard("Six isometric planks") { if(stats?.holdsByExercise.isNullOrEmpty())EmptyText("Warm-up performances will appear here.") else stats!!.holdsByExercise.forEach{(name,seconds)->Text("$name · ${durationShort(seconds)}",Modifier.padding(vertical=5.dp)) } } }
}

@Composable
fun BodyweightScreen(measurements:List<BodyweightMeasurement>,onBack:()->Unit,onSave:(UUID?,Double,LocalDate)->Unit,onDelete:(UUID)->Unit) {
    var editing by remember{mutableStateOf<BodyweightMeasurement?>(null)}
    var period by remember { mutableStateOf(AnalyticsPeriod.ALL_TIME) }
    val today=LocalDate.now()
    val visible=measurements.filter { period==AnalyticsPeriod.ALL_TIME || period.range(today).contains(it.measuredAt.atZone(ZoneId.systemDefault()).toLocalDate()) }
    Column(Modifier.fillMaxSize().padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Header("Bodyweight",onBack)
        Text("Latest measurement",style=MaterialTheme.typography.titleSmall)
        Text(measurements.lastOrNull()?.let{"${fmt(it.weightKg)} kg"}?:"No measurements yet",style=MaterialTheme.typography.headlineSmall,color=GymTrackerColors.accent)
        OutlinedButton(onClick={editing=BodyweightMeasurement(UUID.randomUUID(),Instant.now(),0.0)}){Text("Add measurement")}
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) { listOf(AnalyticsPeriod.WEEK to "Week",AnalyticsPeriod.MONTH to "Month",AnalyticsPeriod.YEAR to "Year",AnalyticsPeriod.ALL_TIME to "All").forEach{(p,label)->FilterChip(selected=period==p,onClick={period=p},label={Text(label)})} }
        AnalyticsCard("Progression") { if(visible.isEmpty())EmptyText("No measurements in this range.") else LineChart(visible.map{it.weightKg},visible.map{it.measuredAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d"))}) }
        Text("History",style=MaterialTheme.typography.titleMedium)
        if(visible.isEmpty()) EmptyText("No measurements in this range.") else LazyColumn {
            items(visible.reversed(), key={it.id.toString()}) { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                    Text("${m.measuredAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, yyyy"))} · ${fmt(m.weightKg)} kg", Modifier.weight(1f).clickable { editing=m }.padding(vertical=9.dp))
                    TextButton(onClick={editing=m}) { Text("Edit") }
                    TextButton(onClick={onDelete(m.id)}) { Text("Delete") }
                }
            }
        }
    }
    editing?.let { record -> BodyweightDialog(record, onDismiss={editing=null}, onSave={kg,date->onSave(if(measurements.any{it.id==record.id})record.id else null,kg,date);editing=null}) }
}

@Composable private fun BodyweightDialog(record:BodyweightMeasurement,onDismiss:()->Unit,onSave:(Double,LocalDate)->Unit) {
    var weight by remember(record.id){mutableStateOf(if(record.weightKg>0)fmt(record.weightKg)else"")}
    var date by remember(record.id){mutableStateOf(record.measuredAt.atZone(ZoneId.systemDefault()).toLocalDate().toString())}
    val kg=weight.toDoubleOrNull();val parsed=runCatching{LocalDate.parse(date)}.getOrNull()
    AlertDialog(onDismissRequest=onDismiss,title={Text(if(record.weightKg>0)"Edit measurement" else "New measurement")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(weight,{weight=it},label={Text("Weight (kg)")},singleLine=true);OutlinedTextField(date,{date=it},label={Text("Date (YYYY-MM-DD)")},singleLine=true);if(weight.isNotBlank()&&(kg==null||kg<=0||!kg.isFinite()||parsed==null))Text("Enter a positive weight and valid date",color=MaterialTheme.colorScheme.error)}} ,confirmButton={TextButton(enabled=kg!=null&&kg>0&&kg.isFinite()&&parsed!=null,onClick={onSave(kg!!,parsed!!)}){Text("Save")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}

@Composable private fun Header(title:String,onBack:()->Unit){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){TextButton(onClick=onBack){Text("‹ Back")};Text(title,style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(top=10.dp))}}
