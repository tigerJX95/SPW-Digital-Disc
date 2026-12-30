"""Check sessions with and without route information."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
from case_timing import (EARLY_HEADER, COMPOSE_HEADER, EDGE_HEADER, FACE_HEADER, DRAG_HEADER, HEADER, LID_HEADER,
                         PHASE_HEADER, SPIN_HEADER, RETURN_HEADER, WARM_HEADER, rows)

sample = """t START x; rc15Revision=7; entryTrace=on
t PRESENTATION_READY from=primary motion=CLASSIC packaging=GATEFOLD
t FIRST_REVEAL_DRAW pattern=RAYS
t ENTRY_TIMING firstPaintAfterUs=12345 maxPaintGapUs=35000 beforeGapUs=0
t PRESENTATION_READY from=primary motion=JEWEL_CASE packaging=JEWEL
t ORBIT_SLOW action=ENTER maxGapUs=123456 gapStage=LID gapHostCallbackUs=120001
t START x; rc15Revision=8;
t ORBIT_FIRST_ENTER action=ENTER gapHostCallbackUs=-1
t ORBIT_OK action=OPEN packaging=JEWEL pattern=INK gapStage=HINGE maxGapUs=17334
t ORBIT_INTERRUPTED action=TAKE packaging=GATEFOLD gapStage=MOVE
"""
data = [dict(zip(HEADER, row, strict=True)) for row in rows(sample.splitlines())]
assert len(data) == 5
a, b, c, d, e = data
assert not a["packaging"] and a["pattern"] == "RAYS" and a["first_ms"] == "12.345" and a["before_ms"] == "0.000"
assert b["packaging"] == "JEWEL" and b["gap_ms"] == "123.456" and b["callback_ms"] == "120.001" and not b["pattern"]
assert c["revision"] == "8" and c["run"] == 2 and not c["callback_ms"] and not c["packaging"]
assert d["packaging"] == "JEWEL" and d["pattern"] == "INK" and d["stage"] == "HINGE"
assert e["status"] == "ORBIT_INTERRUPTED" and e["packaging"] == "GATEFOLD"
print("PASS flat vs case, route changes, missing metrics, interrupted actions and session reset")

extra = """t DISC_SETTINGS patternTransparency=18
t START x; rc15Revision=9;
t PRESENTATION_READY motion=JEWEL_CASE packaging=JEWEL from=primary
t VINYL_COLOR followCover=false source=RANDOM rgb=#b98de1 pattern=RAYS
t ORBIT_OK action=TAKE startLid=CLOSED mergedAlign=true hingeGapUs=13555 detachUs=582123
t COVER_RETURN_HANDOFF maxPaintGapUs=75785 gapStage=COVER
t PRESENTATION_READY motion=CLASSIC packaging=GATEFOLD
t ORBIT_INTERRUPTED action=TAKE startLid=PARTIAL detachUs=-1
"""
f, g, h = [dict(zip(HEADER, row, strict=True)) for row in rows(extra.splitlines())]
assert (f["start_lid"], f["merged_align"], f["hinge_ms"], f["detach_ms"]) == ("CLOSED", "true", "13.555", "582.123")
assert f["color_source"] == "RANDOM" and f["follow_cover"] == "false" and f["pattern_transparency"] == "18"
assert (g["action"], g["gap_ms"], g["stage"]) == ("RETURN", "75.785", "COVER")
assert not h["detach_ms"] and not h["color_source"] and not h["follow_cover"]
print("PASS closed pickup, release latency, dye source, return handoff and negative markers")


stalls = """t START x; rc15Revision=12;
t ORBIT_SLOW action=EXIT gapPendingUs=81814 gapWakeUs=64000 gapWakePosted=true wakePosts=1
t ORBIT_OK action=ENTER gapPendingUs=-1 gapWakeUs=-1 gapWakePosted=false wakePosts=0
"""
j, k = [dict(zip(HEADER, row, strict=True)) for row in rows(stalls.splitlines())]
assert (j["pending_ms"], j["wake_ms"], j["wake_posted"], j["wake_posts"]) == ("81.814", "64.000", "true", "1")
assert not k["pending_ms"] and not k["wake_ms"] and not a["wake_posted"]
print("PASS pending pose and optional frame request, including legacy logs")

spin = """t ORBIT_SLOW action=OPEN spinPairs=32 spinFirstUs=134600 spinMaxMilliDeg=612 spinGapMilliDeg=-1
t ORBIT_OK action=TAKE spinPairs=43 spinFirstUs=108330 spinMaxMilliDeg=271 spinGapMilliDeg=215 spinVisibleUs=79444 spinMaxIntervalUs=17325 backdrop=SCROLL
"""
x, y = [dict(zip(HEADER, row, strict=True)) for row in rows(spin.splitlines())]
assert (x["spin_pairs"], x["spin_first_ms"], x["spin_max_deg"]) == ("32", "134.600", "0.612")
assert not x["spin_gap_deg"] and y["spin_gap_deg"] == "0.215" and not a["spin_pairs"]
assert not x["spin_visible_ms"] and not x["spin_max_interval_ms"] and not x["backdrop"]
assert (y["spin_visible_ms"], y["spin_max_interval_ms"], y["backdrop"]) == ("79.444", "17.325", "SCROLL")
print("PASS first observed spin, wrap-safe step and covered frames")

q = """t ORBIT_SLOW action=TAKE gapTrayFrom=EDGE gapTrayTo=EDGE firstEdgeUs=155718 edgeDraws=6 gapWakeCostUs=95 gapEdtUs=231 gapWakeToDrawUs=37002 gapApi=DIRECT3D earlyBacking=true firstBacking=HIT
t ORBIT_OK action=OPEN gapEdtUs=-1 gapWakeCostUs=-1
"""
first, second = [dict(zip(HEADER, row, strict=True)) for row in rows(q.splitlines())]
assert first["tray_from"] == first["tray_to"] == "EDGE" and first["first_edge_ms"]=="155.718"
assert first["edge_draws"]=="6" and first["early_backing"]=="true" and first["first_backing"]=="HIT"
assert first["graphics_api"]=="DIRECT3D" and first["wake_to_draw_ms"]=="37.002"
assert first["edt_ms"]=="0.231" and first["wake_cost_ms"]=="0.095" and not second["edt_ms"] and not x["tray_from"]
print("PASS scheduling and surface diagnostics, missing and late queue markers")

phase = """t START rc15Revision=15; dispatchTrace=on
t ORBIT_SLOW action=TAKE startLid=CLOSED gapRenderPhase=FLUSH gapRenderAtUs=58000 gapProbeUs=130 endDrawUs=3401 endTimer=true endRetry=false gapTimerTicks=11 gapHostFrames=1 liftFrom=305 liftTo=366 discFrom=0 discTo=0 liftFrames=11 liftCachedFrames=11 gaps20ms=9"""
d, = [dict(zip(HEADER, row, strict=True)) for row in rows(phase.splitlines())]
assert (d["render_phase"], d["render_at_ms"], d["probe_ms"], d["end_draw_ms"]) == ("FLUSH","58.000","0.130","3.401")
assert d["end_timer"] == "true" and d["end_retry"] == "false" and d["disc_to"]=="0"
assert d["lift_cached_frames"] == "11" and not a["render_phase"] and not b["end_timer"]
print("PASS renderer stage, final disc draw, legacy fields and original phase units")

transition="""t START rc15Revision=15
t DISC_SETTINGS patternTransparency=20
t PRESENTATION_READY from=playbackBar motion=JEWEL_CASE packaging=JEWEL
t COVER_OWNED hostW=1024.0 hostH=1024.0
t VINYL_COLOR pattern=MARBLE
t FIRST_REVEAL_DRAW pattern=PENDING artwork=generated
t ENTRY_TIMING paintGaps25ms=8
t COVER_OWNED hostW=4000.0 hostH=4000.0
t ORBIT_OK action=OPEN pattern=OFF
t PRESENTATION_READY from=primary motion=JEWEL_CASE packaging=GATEFOLD
t COVER_OWNED hostW=private/path hostH=/Users/example
t ENTRY_TIMING entry=1
t START rc15Revision=13
t ORBIT_OK action=TAKE"""
t1,t2,t3,t4 = [dict(zip(HEADER,line,strict=True)) for line in rows(transition.splitlines())]
assert t1["last_host_w"]=="1024.0" and t1["entry_artwork"]=="generated" and t1["entry_gaps_over_25ms"]=="8"
assert t1["pattern"]=="PENDING" and t2["pattern"]=="OFF" and t1["entry_pattern"]==t2["entry_pattern"]=="MARBLE"
assert t2["last_host_h"]=="4000.0" and not t3["last_host_w"] and not t3["last_host_h"]
assert not t3["entry_artwork"] and not t4["entry_pattern"] and not t4["pattern_transparency"]
print("PASS entry vs visible pattern, host dimensions, missing data, no path passthrough")

rc = """t START 1.22.0 Host Binding
t PRESENTATION_READY motion=JEWEL_CASE packaging=GATEFOLD flow=OFF
t DISC_LAYOUT_APPLIED motion=JEWEL_CASE packaging=GATEFOLD
t ENTRY_TIMING entry=1
t ORBIT_SLOW action=TAKE flow=ON drawRequests=4 drawMerged=2
t CASE_PHASE action=TAKE band=HINGE_START maxGapUs=83215 renderPhase=FLUSH flow=ON
t CASE_PHASE action=TAKE band=FREE maxGapUs=226968 fromPm=886 toPm=908 latePhase=COMPOSITION_WAIT lateAtUs=139000 maskPx=/private flow=ON
t ORBIT_OK action=RESEAT flow=UNKNOWN
t START /private/path
t ENTRY_TIMING entry=2
t ORBIT_OK action=TAKE flow=/private/file"""
a,b,c,d,e = [dict(zip(HEADER,line,strict=True)) for line in rows(rc.splitlines())]
u,v = [dict(zip(PHASE_HEADER,line,strict=True)) for line in rows(rc.splitlines(), phases=True)]
assert not a["revision"] and a["version"] == "1.22.0" and a["flow"] == "OFF"
assert b["flow"]=="ON" and b["draw_merged"]=="2" and b["draw_requests"]=="4"
assert u["orbit_id"] == v["orbit_id"] == b["orbit_id"] == 1 and c["orbit_id"]==2 and e["orbit_id"]==1
assert u["render_phase"]=="FLUSH" and v["late_phase"]=="COMPOSITION_WAIT" and v["late_at_ms"]=="139.000"
assert v["gap_ms"]=="226.968" and v["from_permille"]=="886" and not v["mask_px"]
assert c["flow"]=="UNKNOWN" and not d["flow"] and not e["flow"] and not e["version"]
print("PASS version number, flow isolation, redraw counts and separately joined phase peaks")

seq = """t START 1.22.0 Host Binding
t ORBIT_OK action=OPEN spinFirstUs=-1 spinMaxMilliDeg=0
t CASE_SPIN_START action=OPEN packaging=GATEFOLD gapUs=16342 stepMilliDeg=1
t CASE_SPIN_START action=TAKE packaging=JEWEL gapUs=20000 stepMilliDeg=2
t ORBIT_OK action=TAKE spinFirstUs=580000
t START 1.22.0 Host Binding
t CASE_SPIN_START action=OPEN packaging=bad/path gapUs=bad stepMilliDeg=-1"""
plain = [dict(zip(HEADER, r, strict=True)) for r in rows(seq.splitlines())]
assert len(plain) == 2 and not plain[0]["spin_first_ms"] and plain[0]["spin_max_deg"] == "0.000"
assert plain[1]["spin_first_ms"] == "580.000" and not list(rows(seq.splitlines(), phases=True))
one,two,bad = [dict(zip(SPIN_HEADER, r, strict=True)) for r in rows(seq.splitlines(), spin_starts=True)]
assert one["open_to_spin_ms"] == "16.342" and one["line"] == 3 and one["version"] == "1.22.0"
assert two["action"] == "TAKE" and two["first_step_deg"] == "0.002" and two["run"] == 1
assert bad["run"] == 2 and not bad["open_to_spin_ms"] and not bad["packaging"] and not bad["first_step_deg"]
assert not list(rows(rc.splitlines(), spin_starts=True))
print("PASS spin observations preserve the original action denominator and timing semantics")

rc18 = """t START 1.22.0 Host Binding
t PRESENTATION_READY from=primary motion=JEWEL_CASE packaging=JEWEL lidId=3
t CASE_LID action=ENTRY packaging=JEWEL lidId=3 phase=OPEN_DRAW ageUs=0 targetUs=80000
t ENTRY_TIMING maxPaintGapUs=72345
t CASE_LID action=ENTRY packaging=JEWEL lidId=3 phase=SPIN_RELEASE ageUs=83000 targetUs=80000
t CASE_SPIN_START action=ENTRY packaging=JEWEL gapUs=102345 stepMilliDeg=5 lidId=3
t CASE_LID action=ENTRY packaging=JEWEL lidId=3 phase=RAMP_END ageUs=248000 targetUs=240000 maxGapUs=68450
t CASE_LID action=ENTER packaging=JEWEL lidId=4 phase=SPIN_STOP ageUs=0 targetUs=33000
t CASE_LID action=ENTER packaging=JEWEL lidId=4 phase=CLOSE_START ageUs=36999 targetUs=33000
t CASE_LID action=ENTER packaging=JEWEL lidId=4 phase=CLOSE_END ageUs=356999 targetUs=33000
t ORBIT_SLOW action=ENTER gapStage=LID maxGapUs=90120 lidId=4 activeGapUs=60000
t CASE_PHASE action=ENTER gapStage=LID slowCount=1 maxGapUs=90120
t CASE_LID action=RETURN packaging=JEWEL lidId=5 phase=STILL ageUs=0 targetUs=0
t COVER_RETURN_HANDOFF lidId=5 maxPaintGapUs=33000 activeGapUs=33000
t START 1.22.0 Host Binding
t CASE_LID action=bad/path packaging=bad/path lidId=private phase=bad/path ageUs=-1 targetUs=err
t ENTRY_TIMING maxPaintGapUs=71234"""
events = [dict(zip(LID_HEADER, r, strict=True)) for r in rows(rc18.splitlines(), lids=True)]
assert len(events) == 9 and events[0]["phase"] == "OPEN_DRAW" and events[1]["elapsed_ms"] == "83.000"
assert events[2]["open_to_spin_ms"] == "102.345" and events[2]["phase"] == "FIRST_STEP"
assert events[3]["ramp_gap_ms"] == "68.450" and not events[3]["open_to_spin_ms"]
assert events[5]["target_ms"] == "33.000" and events[5]["elapsed_ms"] == "36.999"
assert events[7]["target_ms"] == "0.000" and events[8]["run"] == 2 and not any(list(events[8].values())[4:])
assert [dict(zip(HEADER, r, strict=True))["lid_id"] for r in rows(rc18.splitlines())] == ["3","4","5",""]
assert [dict(zip(HEADER, r, strict=True))["active_gap_ms"] for r in rows(rc18.splitlines())] == ["","60.000","33.000",""]
assert len(list(rows(rc18.splitlines(), phases=True))) == len(list(rows(rc18.splitlines(), spin_starts=True))) == 1
print("PASS open/stop/close, distinct hold and ramp observations, explicit IDs, stale session and invalid fields")

rc19 = """t START 1.22.0 Host Binding; pageOpenDraw=on
t PRESENTATION_READY from=playbackBar motion=JEWEL_CASE packaging=GATEFOLD lidId=7
t CASE_LID action=ENTRY packaging=GATEFOLD lidId=7 phase=OPEN_DRAW ageUs=0 targetUs=80000
t CASE_LID action=ENTRY packaging=GATEFOLD lidId=7 phase=OPEN_CONFIRM ageUs=125000 targetUs=80000
t ENTRY_TIMING maxPaintGapUs=125000
t CASE_LID action=ENTRY packaging=GATEFOLD lidId=7 phase=SPIN_RELEASE ageUs=127000 targetUs=80000
t CASE_SPIN_START action=ENTRY packaging=GATEFOLD lidId=7 gapUs=148000 stepMilliDeg=3"""
events = [dict(zip(LID_HEADER, r, strict=True)) for r in rows(rc19.splitlines(), lids=True)]
assert [e["phase"] for e in events] == ["OPEN_DRAW", "OPEN_CONFIRM", "SPIN_RELEASE", "FIRST_STEP"]
assert [e["elapsed_ms"] for e in events] == ["0.000", "125.000", "127.000", ""]
assert all(e["version"] == "1.22.0" and e["lid_id"] == "7" for e in events)
assert events[-1]["open_to_spin_ms"] == "148.000"
assert len(list(rows(rc19.splitlines()))) == len(list(rows(rc19.splitlines(), spin_starts=True))) == 1
print("PASS first full draw, later confirmation, release and first step kept distinct")

rc20 = """t START 1.22.0 Host Binding; spineFadeTrial=on
t ORBIT_SLOW action=ENTER maxGapUs=133690 gapStage=LID packaging=JEWEL spineStrips=4 spineLayers=0
t CASE_PHASE action=ENTER band=LID gapStage=LID maxGapUs=133690 fromPm=307 toPm=340 spineFrom=STRIP spineTo=STRIP packaging=JEWEL
t ORBIT_OK action=ENTER maxGapUs=12340 gapStage=LID packaging=GATEFOLD spineStrips=0 spineLayers=5
t ORBIT_OK action=OPEN maxGapUs=15000 packaging=JEWEL"""
a, b, c = [dict(zip(HEADER, r, strict=True)) for r in rows(rc20.splitlines())]
phase, = [dict(zip(PHASE_HEADER, r, strict=True)) for r in rows(rc20.splitlines(), phases=True)]
assert [(r["spine_strips"], r["spine_layers"]) for r in (a,b,c)] == [("4","0"),("0","5"),("","")]
assert phase["spine_from"] == phase["spine_to"] == "STRIP" and phase["orbit_id"] == a["orbit_id"]
assert all(not dict(zip(HEADER,r,strict=True))["spine_strips"] for r in rows(rc19.splitlines()))
print("PASS entry spine paths, phase join, gatefold control and older logs")

rc22 = """t START 1.22.0 Host Binding; rimTrial=on
t PRESENTATION_READY from=playbackBar motion=JEWEL_CASE packaging=JEWEL amount=100 flow=ON lidId=2
t CASE_OPEN_SOURCE bp=0 sameAlbum=false retainedFace=false
t ENTRY_TIMING from=playbackBar maxPaintGapUs=92021 rimDraws=24 sourceChanges=1 trackChanges=1
t ORBIT_SLOW action=OPEN maxGapUs=191769 rimDraws=21 packaging=JEWEL
t COVER_RETURN_HANDOFF maxPaintGapUs=17000 rimDraws=18"""
a,b,c = [dict(zip(HEADER,r,strict=True)) for r in rows(rc22.splitlines())]
assert [r["rim_draws"] for r in (a,b,c)] == ["24","21","18"]
assert a["source_changes"] == a["track_changes"] == "1" and a["origin"] == "playbackBar"
assert b["source_changes"] == c["track_changes"] == ""
assert all(not dict(zip(HEADER,r,strict=True))["rim_draws"] for r in rows(rc20.splitlines()))
print("PASS uninterrupted opening counters, rim usage and compatibility")

swing = """t START 1.22.0 Host Binding; caseSwing=2
t PRESENTATION_READY from=primary motion=JEWEL_CASE packaging=GATEFOLD amount=100
t ENTRY_TIMING from=primary maxPaintGapUs=12000 spineHidden=3 spineReuse=11 titleReuse=5 shadeCut=0 firstExposeUs=10750 firstVinylAtUs=11002
t ORBIT_OK action=ENTER maxGapUs=16000 packaging=GATEFOLD spineHidden=0 spineReuse=9 titleReuse=4 shadeCut=11
t COVER_RETURN_HANDOFF maxPaintGapUs=19000 spineHidden=1 spineReuse=8 titleReuse=2 shadeCut=0"""
a,b,c = [dict(zip(HEADER,r,strict=True)) for r in rows(swing.splitlines())]
assert [r["spine_hidden"] for r in (a,b,c)] == ["3","0","1"]
assert [r["spine_reuse"] for r in (a,b,c)] == ["11","9","8"]
assert a["first_expose_ms"] == "10.750" and a["first_vinyl_ms"] == "11.002" and not b["first_expose_ms"]
assert b["title_reuse"] == "4" and b["shade_cut"] == "11"
assert all(not dict(zip(HEADER,r,strict=True))["shade_cut"] for r in rows(rc22.splitlines()))
print("PASS case swing reuse counters and older logs")

passes = """t START 1.22.0 Host Binding; firstUse=1
t FIRST_USE route=JEWEL vinyl=true state=QUEUED resumeAt=0
t FIRST_USE route=JEWEL vinyl=true state=SUBMIT ticket=3 n=1/8
t FIRST_USE state=FOLLOW ticket=9 nextDrawUs=421000
t FIRST_USE state=FOLLOW ticket=3 nextDrawUs=24811
t PRESENTATION_READY from=primary motion=JEWEL_CASE packaging=JEWEL
t ENTRY_TIMING firstPaintAfterUs=25200
t FIRST_USE route=JEWEL vinyl=true state=SUBMIT ticket=4 n=8/8
t FIRST_USE route=JEWEL vinyl=true state=SUBMITTED parts=8
t FIRST_USE state=FOLLOW ticket=4 nextDrawUs=16789
t ORBIT_SLOW action=OPEN packaging=JEWEL
t ORBIT_OK action=OPEN packaging=JEWEL
t ORBIT_OK action=OPEN packaging=GATEFOLD
t ORBIT_OK action=TAKE startLid=CLOSED packaging=JEWEL
t ORBIT_OK action=TAKE startLid=OPEN packaging=JEWEL
t ORBIT_OK action=TAKE startLid=CLOSED packaging=JEWEL
t START 1.22.0 Host Binding; firstUse=1
t ORBIT_OK action=OPEN packaging=JEWEL"""
cases = [dict(zip(HEADER, r, strict=True)) for r in rows(passes.splitlines())]
assert [r["occurrence"] for r in cases] == [1,1,2,1,1,1,2,1]
assert [r["last_prep_steps"] for r in cases] == ["1","8","8","","8","8","8",""]
assert cases[1]["last_prep_state"] == "SUBMITTED" and cases[1]["max_follow_ms"] == "24.811"
assert not cases[-1]["max_follow_ms"] and not cases[3]["last_prep_vinyl"]
assert not next(rows(["t ENTRY_TIMING from=primary"]))[HEADER.index("occurrence")]
print("PASS per-session attempt counts, opening vs pickup, partial warmup and follow-up timing")

from case_timing import TRACK_HEADER
rc23 = """t START 1.22.0 Host
t TRACK_ENTRY_START fastPattern=false burst=true totalUs=295901
t START 1.22.0 Host
t FIRST_USE route=JEWEL vinyl=true local=true state=SUBMIT page=VIEWER step=CLOSED n=1/8 ticket=1
t ORBIT_OK action=OPEN packaging=JEWEL
t TRACK_ENTRY_START fastPattern=true burst=true rollingBurst=true sourceWaitUs=47000 settleUs=130000 totalUs=177000"""
a,b=[dict(zip(TRACK_HEADER,r,strict=True)) for r in rows(rc23.splitlines(),tracks=True)]
assert a['run']==1 and a['rolling_burst']=="" and a['total_ms']=="295.901"
assert b['run']==2 and b['rolling_burst']=="true" and b['source_wait_ms']=="47.000"
entry,=rows(rc23.splitlines())
assert entry[-3:]==("true","VIEWER","CLOSED")
print("PASS warmup page, local sample, priority and separate track waits")

trial = """t START 1.22.0 Host Binding; composeLayers=true; composeClock=true; entryTrace=on
t COMPOSE_CLOCK owner=host mode=ROLLING version=1
t ENTRY_TIMING entry=1
t COMPOSE_STATS mode=ROLLING lidId=0 hostTicks=22 plateRecords=1 plateReuse=20 lidRecords=0 lidReuse=0 sleeveDraws=23 failures=0
t COMPOSE_CLOCK_FALLBACK reason=timeout ticks=23
t START v1.22.0 Host Binding; composeLayers=true; composeClock=false
t COMPOSE_FALLBACK mode=CLASSIC part=local reason=/private/name
t START 1.22.0 Host Binding
t ENTRY_TIMING entry=2"""
t1,t2,t3,t4 = [dict(zip(COMPOSE_HEADER,line,strict=True)) for line in rows(trial.splitlines(),compose=True)]
assert t1["version"]=="1.22.0" and t1["owner"]=="host" and t1["clock"]=="true"
assert t2["plate_reuse"]=="20" and t2["host_ticks"]=="22" and t2["sleeve_draws"]=="23"
assert t3["reason"]=="timeout" and t3["host_ticks"]=="23"
assert t4["run"]==2 and not t4["reason"] and t4["clock"]=="false" and t4["layers"]=="true"
assert [dict(zip(HEADER,r,strict=True))["version"] for r in rows(trial.splitlines())]==["1.22.0","1.22.0"]
print("PASS version markers, Compose owners, counters, fallbacks, missing data and path exclusion")

# Check mixed log formats and ensure START resets the version in each session.
release = "1.22.0"
formats = (release, f"{release}-RC1", f"{release}-test.2", release)
history = [line for i, label in enumerate(formats, 1)
           for line in (f"t START v{label} Host Binding", f"t ENTRY_TIMING entry={i}")]
parsed = [dict(zip(HEADER, row, strict=True)) for row in rows(history)]
assert [row["version"] for row in parsed] == list(formats)
assert [row["run"] for row in parsed] == list(range(1, len(formats) + 1))

case_trial = """t START 1.22.0 Host Binding; composeLayers=true; composeClock=true; composeCases=true
t COMPOSE_CASE lidId=51 action=ENTER frames=45 hinge=29 projected=38 tray=33 mount=17 page=12 flight=0 records=7 reuse=61 failures=0
t CASE_WAIT lidId=51 action=ENTER gapUs=131675 earlyRender=FLUSH earlyEdt=RUNNABLE earlyAtUs=51000 lateRender=NONE
t COMPOSE_CLOCK_FALLBACK reason=timeout ticks=10202 silentUs=501100 lidId=52 action=OPEN
t START 1.22.0 Host Binding; composeClock=true
t COMPOSE_STATS mode=JEWEL_CASE lidId=9 hostTicks=22 plateReuse=31"""
a,b,c,d=[dict(zip(COMPOSE_HEADER,row,strict=True)) for row in rows(case_trial.splitlines(),compose=True)]
assert a["version"]=="1.22.0" and a["cases"]=="true" and a["case_reuse"]=="61" and a["mount"]=="17"
assert b["early_render"]=="FLUSH" and b["wait_gap_ms"]=="131.675" and b["late_render"]=="NONE" and b['early_ms']=="51.000"
assert c["reason"]=="timeout" and c["silent_ms"]=="501.100" and c["lid_id"]=="52"
assert d["cases"]=="" and d["plate_reuse"]=="31" and d["run"]==2
print("PASS case layers, passive samples, startup/reset and backward-compatible fields")

rc25 = """t START 1.22.0 Host Binding; caseClock=HOST_FIRST; caseWait=1
t CASE_CLOCK lidId=12 action=ENTER owner=host policy=HOST_FIRST
t CASE_WAIT lidId=12 action=ENTER gapUs=131588 earlyRender=FLUSH earlyEdt=WAITING earlyAtUs=40278 lateRender=FLUSH lateEdt=WAITING lateAtUs=115402
t CASE_CLOCK_FALLBACK lidId=12 action=ENTER reason=timeout silentUs=500010
t START 1.22.0 Host Binding; caseClock=RC24; caseWait=1
t CASE_WAIT lidId=1 action=RETURN gapUs=34111 earlyRender=NONE lateRender=NONE
t START 1.22.0 Host Binding; composeCases=true
t COMPOSE_CASE lidId=44 action=OPEN frames=17"""
a,b,c,d,e=[dict(zip(COMPOSE_HEADER,o,strict=True)) for o in rows(rc25.splitlines(),compose=True)]
assert a['owner']=='host' and a['case_policy']=='HOST_FIRST' and a['version']=='1.22.0'
assert b['wait_gap_ms']=='131.588' and b['case_policy']=='HOST_FIRST' and b['late_render']=='FLUSH'
assert c['silent_ms']=='500.010' and c['action']=='ENTER' and c['reason']=='timeout'
assert d['case_policy']=='RC24' and d['early_render']=='NONE' and d['lid_id']=='1'
assert not e['case_policy'] and e['cases']=='true' and e['version']=='1.22.0'
print('PASS clock and wait, legacy policy and session boundaries')

backend_trial="""t START 1.22.0 Host Binding; caseClock=HOST_FIRST
t CASE_BACKEND packaging=JEWEL api=DIRECT3D policy=HOST_FIRST
t CASE_CLOCK lidId=13 action=ENTER owner=host
t CASE_BACKEND packaging=GATEFOLD api=NO_LAYER policy=HOST_FIRST
t CASE_CLOCK lidId=14 action=OPEN owner=host
t START 1.22.0 Host Binding
t COMPOSE_CASE lidId=1 action=OPEN"""
x,y,z,u,v=[dict(zip(COMPOSE_HEADER,o,strict=True)) for o in rows(backend_trial.splitlines(),compose=True)]
assert x['backend']==y['backend']=='DIRECT3D' and y['packaging']=='JEWEL'
assert z['backend']==u['backend']=='NO_LAYER' and u['packaging']=='GATEFOLD'
assert not v['backend'] and not v['packaging']
print('PASS renderer identification, unknown layer and startup isolation')

from case_timing import PACING_HEADER
pacing_trial = """t START 1.22.0 Host Binding
t FRAME_PACING action=OPEN packaging=JEWEL lidId=4 occurrence=1 hostHz=121.4 displayHz=100 drawBins=1/0/2/0/0/1/1 drawLong=1 shortLate=2
t CASE_PHASE action=OPEN
t START 1.22.0 Host Binding
t FRAME_PACING action=SPIN hostHz=NA displayHz=NA drawHz=31.4 hostBins==evil drawBins=1/2/3 drawLong=-2 firstDrawUs=-1 path=PRIVATE"""
x, y = [dict(zip(PACING_HEADER, row, strict=True)) for row in rows(pacing_trial.splitlines(), pacing=True)]
assert x['hostHz']=='121.4' and x['displayHz']=='100' and x['drawBins']=='1/0/2/0/0/1/1' and x['drawLong']=='1' and x['shortLate']=='2'
assert x['run']==1 and y['run']==2 and y['version']=='1.22.0' and y['drawHz']=='31.4'
assert not any(y[k] for k in ('hostHz','displayHz','drawBins','hostBins','drawLong','firstDrawUs'))
assert 'PRIVATE' not in str(y) and not list(rows(['t FRAME_PACING action=SPIN']))
print('PASS pacing CSV, separated sessions, unknown readings, safe numeric fields and bins')

assert all(x[k]=='' for k in ('clockPolicy','timerHeld','timerCalls','clockLoss'))
trial_columns = ("trial", "fullPasses", "blockPasses", "coverPasses")
assert all(x[k] == "" for k in trial_columns)
trial_lines = [
    "t START 1.22.0 Host Binding",
    "t FRAME_PACING action=OPEN trial=C fullPasses=0 blockPasses=32 coverPasses=1",
    "t FRAME_PACING action=CLOSE trial=Z fullPasses=1.4 blockPasses=-2 coverPasses==bad",
]
ok, bad = [dict(zip(PACING_HEADER, row, strict=True)) for row in rows(trial_lines, pacing=True)]
assert tuple(ok[k] for k in trial_columns) == ("C", "0", "32", "1")
assert all(bad[k] == "" for k in trial_columns)
print("PASS actual case path counts, rejected invalid values and legacy empty columns")
counts = ("projectionPasses", "printPasses", "trayPasses", "discPasses")
assert all(ok[k] == "" for k in counts)
for mode in "DEF":
    lines = ["t START 1.22.0 Host Binding",
             f"t FRAME_PACING action=OPEN trial={mode} projectionPasses=31 printPasses=29 trayPasses=26 discPasses=19 peakFrom=SOLID_PRINT peakTo=SOLID_PRINT_TRAY_DISC",
             "t FRAME_PACING action=OPEN trial=M projectionPasses=-3 printPasses=x trayPasses=1.2 discPasses==5"]
    valid, rejected = [dict(zip(PACING_HEADER, row, strict=True)) for row in rows(lines, pacing=True)]
    assert valid["peakFrom"] == "SOLID_PRINT" and valid["peakTo"] == "SOLID_PRINT_TRAY_DISC"
    assert valid["trial"] == mode and tuple(valid[k] for k in counts) == ("31", "29", "26", "19")
    assert all(rejected[k] == "" for k in ("trial",) + counts)
print("PASS projected paths, selective artwork counts and older formats")
for mode in "GHI":
    clip = "BYPASS" if mode == "I" else "CUT"
    counters = ("trayClipPasses", "trayBypassPasses", "hiddenDiscPasses", "blockDiscPasses")
    assert all(valid[k] == "" for k in counters)
    records = [
        "t START 1.22.0 Host Binding",
        f"t FRAME_PACING action=OPEN trial={mode} trayClipPasses=3 trayBypassPasses=0 hiddenDiscPasses=5 blockDiscPasses=7 peakClipFrom={clip} peakClipTo=NONE",
        "t FRAME_PACING action=OPEN trial=M trayClipPasses=NaN trayBypassPasses=2.4 hiddenDiscPasses=-1 blockDiscPasses=/path peakClipFrom=/private peakClipTo=X",
        f"t CASE_PHASE action=OPEN band=HINGE_MID gapStage=HINGE clipFrom={clip} clipTo=NONE",
    ]
    result, invalid = [dict(zip(PACING_HEADER, row, strict=True)) for row in rows(records, pacing=True)]
    assert result["trial"] == mode and tuple(result[k] for k in counters) == ("3", "0", "5", "7")
    assert result["peakClipFrom"] == clip and result["peakClipTo"] == "NONE"
    assert all(invalid[k] == "" for k in counters + ("trial", "peakClipFrom", "peakClipTo"))
    phase, = [dict(zip(PHASE_HEADER, row, strict=True)) for row in rows(records, phases=True)]
    assert phase["clip_from"] == clip and phase["clip_to"] == "NONE"
print("PASS tray clipping, bypass, hidden and substitute counters with legacy compatibility")
for mode, method in zip("JKL", ("SQUARE", "LIVE_CLIP", "BAKED")):
    names = ("squareCdPasses", "liveClipCdPasses", "bakedCdPasses", "cdFallbackPasses", "cdOtherPasses")
    assert all(result[name] == "" for name in names)
    samples = [
        "t START 1.22.0 Host Binding",
        f"t FRAME_PACING action=OPEN trial={mode} squareCdPasses=3 liveClipCdPasses=6 bakedCdPasses=9 cdFallbackPasses=1 cdOtherPasses=0 peakCdFrom=HIDDEN peakCdTo={method}",
        "t FRAME_PACING action=OPEN trial=M squareCdPasses=-2 liveClipCdPasses=abc bakedCdPasses=4.7 peakCdFrom=invalid peakCdTo=/private",
        f"t CASE_PHASE action=OPEN band=HINGE_MID gapStage=HINGE clipFrom=CUT clipTo=CUT cdFrom={method} cdTo=FALLBACK",
    ]
    good, bad = [dict(zip(PACING_HEADER, row, strict=True)) for row in rows(samples, pacing=True)]
    assert good["trial"] == mode and tuple(good[k] for k in names) == ("3", "6", "9", "1", "0")
    assert good["peakCdFrom"] == "HIDDEN" and good["peakCdTo"] == method
    assert all(bad[k] == "" for k in names + ("trial", "peakCdFrom", "peakCdTo"))
    phase, = [dict(zip(PHASE_HEADER, row, strict=True)) for row in rows(samples, phases=True)]
    assert phase["cd_from"] == method and phase["cd_to"] == "FALLBACK" and phase["clip_to"] == "CUT"
print("PASS CD shape and fallback counters independent of tray clipping")
assert good["cdHitPasses"] == "" and good["peakRasterFrom"] == ""
records = [
    "t START 1.22.0 Host Binding",
    "t FRAME_PACING action=OPEN trial=A cdHitPasses=29 cdDirectPasses=0 peakRasterFrom=HIT peakRasterTo=DIRECT",
    "t FRAME_PACING action=OPEN trial=L cdHitPasses=-1 cdDirectPasses=foo peakRasterFrom=NO peakRasterTo=/invalid",
]
ok, invalid = [dict(zip(PACING_HEADER, row, strict=True)) for row in rows(records, pacing=True)]
keys = ("cdHitPasses", "cdDirectPasses", "peakRasterFrom", "peakRasterTo")
assert tuple(ok[k] for k in keys) == ("29", "0", "HIT", "DIRECT") and all(invalid[k] == "" for k in keys)
print("PASS full case CD hit and direct-render diagnostics")
rc35_trial="""t START 1.22.0 Host Binding; caseClock=LID_HOST
t FRAME_PACING action=OPEN packaging=JEWEL clockPolicy=LID_HOST timerHeld=28 timerCalls=0 bridges=0 clockLoss=none
t FRAME_PACING action=CLOSE packaging=GATEFOLD clockPolicy=LID_HOST timerHeld=31 timerCalls=2 bridges=0 clockLoss=timeout
t FRAME_PACING action=ENTER clockPolicy==abc timerHeld=-1 timerCalls=bad clockLoss=bad/msg"""
ok, fallback, invalid = [dict(zip(PACING_HEADER,r,strict=True)) for r in rows(rc35_trial.splitlines(),pacing=True)]
assert ok['clockPolicy']=='LID_HOST' and ok['timerHeld']=='28' and ok['timerCalls']=='0' and ok['clockLoss']=='none'
assert fallback['timerCalls']=='2' and fallback['bridges']=='0' and fallback['clockLoss']=='timeout'
assert not any(invalid[k] for k in ('clockPolicy','timerHeld','timerCalls','clockLoss'))
print('PASS host clock, held timer, fallback with zero bridges and RC34 compatibility')

# A rotated segment can begin mid-session. Preserve the plugin start label
# without inventing a START or substituting the slowest interval in the action.
edge_rows = """t CASE_EDGE action=OPEN end=DONE pluginRun=abc lidId=46 pattern=AMBER painted=INK edgeDraws=4 patternDraws=4 stripDraws=4 firstPm=294 enterUs=9270 insideUs=486106 hostUs=485102 fromPm=294 toPm=312 leaveUs=9972 nextUs=10491
t ORBIT_SLOW action=OPEN maxGapUs=590001
t START 1.22.0 Host Binding
t CASE_EDGE action=CLOSE end=INTERRUPTED pluginRun=def lidId=2 edgeDraws=1 stripDraws=0 firstPm=317 insideUs=-1 hostUs=-1 leaveUs=-1 nextUs=-1 pattern=OFF painted=NONE filename=D:/fake
"""
one, two = [dict(zip(EDGE_HEADER, row, strict=True)) for row in rows(edge_rows.splitlines(), edges=True)]
assert one["run"] == 0 and one["plugin_run"] == "abc" and not one["version"]
assert one["pattern"] == "AMBER" and one["painted"] == "INK" and one["strip_draws"] == "4"
assert (one["inside_ms"], one["host_ms"], one["leave_ms"], one["next_ms"]) == ("486.106", "485.102", "9.972", "10.491")
assert two["run"] == 1 and two["plugin_run"] == "def" and two["version"] == "1.22.0"
assert two["end"] == "INTERRUPTED" and not two["inside_ms"] and not two["next_ms"] and "fake" not in str(two)
assert not list(rows(edge_rows.splitlines()[:1])) and not list(rows(sample.splitlines(), edges=True))
print("PASS pattern strip intervals, missing samples, rotated logs and startup labels")

face_rows = """t START 1.22.0 Host Binding
t CASE_FACE action=OPEN end=DONE pluginRun=a1 lidId=4 packaging=JEWEL pattern=AMBER painted=INK faceDraws=46 swingDraws=45 firstPm=376 enterUs=10451 nextUs=496384 peakUs=496384 hostUs=495025 fromPm=376 toPm=395 restoreUs=12000
t CASE_FACE_NEXT action=OPEN packaging=JEWEL lidId=4 nextUs=89440 pluginRun=a1
t CASE_FACE action=CLOSE end=INTERRUPTED lidId=5 faceDraws=1 nextUs=-1 swingDraws=0 restoreUs=-1 pluginRun=a1
t ORBIT_INPUT packaging=JEWEL steps=20 releaseSteps=1 litDraws=13 presses=4 starts=3 recovered=1 cancels=0 firstDraws=3 maxFirstDrawUs=11025
t ORBIT_INPUT packaging=GATEFOLD steps=5 releaseSteps=1 litDraws=0 recovered=invalid firstDraws=-1 filename=D:/fake
"""
one, two, three = [dict(zip(FACE_HEADER, row, strict=True)) for row in rows(face_rows.splitlines(), faces=True)]
assert one["version"] == "1.22.0" and one["swing_draws"] == "45" and one["painted"] == "INK"
assert one["second_face_ms"] == "496.384" and one["restore_ms"] == "12.000" and not one["after_restore_ms"]
assert two["after_restore_ms"] == "89.440" and not two["second_face_ms"] and two["lid_id"] == one["lid_id"]
assert three["end"] == "INTERRUPTED" and not three["restore_ms"] and not three["second_face_ms"]
first, other = [dict(zip(DRAG_HEADER, row, strict=True)) for row in rows(face_rows.splitlines(), drags=True)]
assert first["max_first_draw_ms"] == "11.025" and first["starts"] == "3" and first["recovered"] == "1"
assert not other["first_draws"] and not other["recovered"] and "fake" not in str(other)
assert not list(rows(edge_rows.splitlines(), faces=True)) and not list(rows(face_rows.splitlines(), edges=True))
print("PASS face intervals, post-restore sample, drag summaries, input filtering and older log compatibility")

assert not first["viewport"] and not other["max_motion_ms"]
cases = """t START v1.22.0
t FIRST_USE route=JEWEL state=SUBMIT ticket=5 page=VIEWER step=REVEAL n=5/12 ticketUs=605 recordUs=212
t FIRST_USE state=FOLLOW ticket=5 nextDrawUs=11575
t CASE_DWELL action=OPEN packaging=JEWEL lidId=7 dwellUs=201400 pluginRun=clip warm=6/12 warmReveal=true warmInside=false pageSubmits=0
t ORBIT_INPUT packaging=JEWEL presses=4 viewport=6 excluded=1 preUsed=0 seen=5 used=1 invalid=0 resync=1 usedSteps=2 unowned=1 rejected=0 motionDraws=16 maxMotionUs=12431 pending=0
t COVER_RETURN_HANDOFF aligned=true holdMs=51 lidId=9 maxPaintGapUs=10500 maxCanvasUs=700 maxHostGapUs=11012
t CASE_PRIMARY_DRAW lidId=9 bindUs=5200 restoreUs=700 toDrawUs=4100 drawUs=1100 totalUs=11100
t START 1.22.0
t CASE_DWELL action=OPEN lidId=8 warm=6/10 warmInside=unknown
t FIRST_USE step=bad/route n=invalid warmReveal=4 ticket=-1 recordUs=-7
t CASE_PRIMARY_DRAW lidId=invalid drawUs=-1 totalUs=D:/fake
""".splitlines()
drag, = [dict(zip(DRAG_HEADER, row, strict=True)) for row in rows(cases, drags=True)]
assert drag["viewport"] == "6" and drag["pre_used"] == "0" and drag["used_steps"] == "2"
assert drag["max_motion_ms"] == "12.431" and drag["pending"] == "0" and drag["resync"] == "1"
job, follow, click, old, bad = [dict(zip(WARM_HEADER, row, strict=True)) for row in rows(cases, warmup=True)]
assert job["version"] == "1.22.0" and job["progress"] == "5/12" and job["record_ms"] == "0.212"
assert follow["ticket"] == job["ticket"] == "5" and follow["next_draw_ms"] == "11.575"
assert click["warm_reveal"] == "true" and click["warm_inside"] == "false" and click["dwell_ms"] == "201.400"
assert old["run"] == 2 and old["progress"] == "6/10" and not old["warm_reveal"] and not old["warm_inside"]
assert not any(bad[k] for k in ("step", "progress", "warm_reveal", "ticket", "record_ms"))
hand, primary, invalid = [dict(zip(RETURN_HEADER, row, strict=True)) for row in rows(cases, returns=True)]
assert hand["lid_id"] == primary["lid_id"] == "9" and hand["max_host_gap_ms"] == "11.012"
assert not hand["total_ms"] and not primary["hold_ms"] and primary["restore_ms"] == "0.700"
assert primary["total_ms"] == "11.100" and not invalid["lid_id"] and not invalid["draw_ms"] and not invalid["total_ms"]
print("PASS drag routing, idle warmup and first primary draw, missing and invalid fields")

early_cases = """t START v1.22.0
t CASE_DWELL action=OPEN packaging=JEWEL lidId=12 warm=5/14 warm050=true warm075=false
t CASE_EARLY action=OPEN status=OK visits=3 intervals=4 fromPm=46 toPm=63 maxGapUs=103719 gapHostCallbackUs=103800 beforeGapUs=450 afterGapUs=620 lidSpineFrom=true lidSpineTo=false rimFrom=true shadeTo=true maskFrom=122 cdFrom=NONE cdTo=DIRECT lidId=12 pluginRun=a2
t CASE_GPU action=OPEN lidId=12 pluginRun=a2 trial=A window=EARLY scope=PLAYER_3D_MAX source=PDH gpuFrameUs=NA status=OK gpuBusyUs=12500 counterUs=131000 windowUs=130850 engines=2
t CASE_GPU window=ACTION status=LATE gpuBusyUs=1234 scope=PLAYER_3D_MAX source=PDH
t CASE_GPU window=EARLY status=OK gpuBusyUs=5678 source=PDH scope=UNKNOWN
t CASE_GPU window=EARLY status=NO_WINDOW gpuBusyUs=NA
t START v1.22.0
t CASE_PHASE fromPm=55
""".splitlines()
gap, gpu, late, other, absent = [dict(zip(EARLY_HEADER, row, strict=True)) for row in rows(early_cases, early=True)]
assert gap["version"] == "1.22.0" and gap["lid_id"] == gpu["lid_id"] == "12"
assert gap["lid_spine_from"] == "true" and gap["lid_spine_to"] == "false" and gap["gap_ms"] == "103.719"
assert gap["cd_from"] == "NONE" and gap["cd_to"] == "DIRECT" and gap["callback_ms"] == "103.800"
assert gpu["window"] == "EARLY" and gpu["gpu_busy_ms"] == "12.500" and gpu["window_ms"] == "130.850"
assert gpu["counter_ms"] == "131.000" and not gpu["gap_ms"]
assert all(not r["gpu_busy_ms"] for r in (gap, late, other, absent))
warm, = [dict(zip(WARM_HEADER, row, strict=True)) for row in rows(early_cases, warmup=True)]
assert warm["warm_050"] == "true" and warm["warm_075"] == "false" and not click["warm_050"]
print("PASS early gaps, separate PDH window, missing counters and preparation progress")

bands = """t START v1.22.0
t CASE_GPU_INIT pluginRun=x4 page=IDLE source=PDH status=OK queueUs=42 initUs=77432
t CASE_DWELL action=OPEN lidId=4 pluginRun=x4 warm=1/14 warm050=true warm075=false viewerWarmPaused=true lastWarmStep=EARLY_050 lastWarmPage=VIEWER sinceWarmUs=368402
t CASE_RANGE window=EARLY action=OPEN status=OK maxGapUs=106643 fromPm=22 toPm=40 fromBp=220 toBp=398 peakStartUs=15000 peakEndUs=121643 lidId=4 pluginRun=x4
t CASE_GPU action=OPEN lidId=4 pluginRun=x4 source=PDH scope=PLAYER_3D_MAX window=EARLY status=OK fromPm=0 toPm=124 readStartUs=357 readEndUs=180100 gpuBusyUs=28521
t CASE_RANGE window=MID action=OPEN status=OK maxGapUs=100027 fromBp=3120 toBp=3300 peakStartUs=299999 peakEndUs=400026 lidId=4 pluginRun=x4
t CASE_GPU action=OPEN lidId=4 pluginRun=x4 source=PDH scope=PLAYER_3D_MAX window=MID status=NO_WINDOW fromPm=NA toPm=NA gpuBusyUs=NA
t CASE_GPU_INIT page=secret/file queueUs=-4 initUs=bad source=PDH status=DISABLED
""".splitlines()
init, head, first, mid, unavailable, invalid = [dict(zip(EARLY_HEADER, row, strict=True)) for row in rows(bands, early=True)]
assert init["init_ms"] == "77.432" and init["init_page"] == "IDLE" and init["queue_ms"]=="0.042"
assert head["window"] == first["window"] == "EARLY" and head["to_bp"] == "398" and head["to_permille"] == "40"
assert head["peak_start_ms"] == "15.000" and head["peak_end_ms"] == "121.643"
assert first["read_start_ms"] == "0.357" and first["read_end_ms"] == "180.100" and first["gpu_busy_ms"] == "28.521"
assert mid["window"] == unavailable["window"] == "MID" and mid["gap_ms"] == "100.027"
assert not unavailable["from_permille"] and not unavailable["gpu_busy_ms"] and not gpu["read_start_ms"]
assert not invalid["init_page"] and not invalid["queue_ms"] and not invalid["init_ms"]
pre, = [dict(zip(WARM_HEADER, row, strict=True)) for row in rows(bands, warmup=True)]
assert pre["last_step"] == "EARLY_050" and pre["last_page"] == "VIEWER" and pre["since_warm_ms"] == "368.402"
assert pre["viewer_warm_paused"] == "true" and not warm["viewer_warm_paused"]
print("PASS band limits, peak times, PDH read offsets, idle prime and last warmup timing")

from case_timing import coverage, COVERAGE_HEADER
windows = """t START v1.22.0
t CASE_WAIT_GAP action=ENTER window=ENTER_LID status=OK gapIndex=1 omitted=0 fromBp=3370 toBp=3770 maxGapUs=143449 peakStartUs=178000 peakEndUs=321449 earlyRender=FLUSH earlyEdt=WAITING earlyAtUs=40402 lateRender=FLUSH lateEdt=WAITING lateAtUs=115321 lidId=3 pluginRun=xx
t CASE_GPU action=ENTER lidId=3 pluginRun=xx scope=PLAYER_3D_MAX source=PDH window=ENTER_LID status=OK gpuBusyUs=18000 counterUs=225000 readStartUs=115000 readEndUs=340000
t CASE_GPU action=OPEN lidId=4 pluginRun=xx scope=PLAYER_3D_MAX source=PDH window=MID status=OK gpuBusyUs=12147 counterUs=139366 readStartUs=298750 readEndUs=438653
t CASE_RANGE window=MID action=OPEN status=OK maxGapUs=94625 peakStartUs=298148 peakEndUs=392773 lidId=4 pluginRun=xx
t CASE_WAIT_GAP action=OPEN status=INTERRUPTED window=EARLY peakStartUs=0 peakEndUs=123555 lidId=4 pluginRun=xx
t CASE_DWELL action=OPEN warm=4/14 warm050=true warm075=true warmEdge=true warmHingeSet=true lastWarmStep=HINGE_SET
t START v1.22.0
t CASE_RANGE window=MID action=OPEN status=OK maxGapUs=94625 peakStartUs=298148 peakEndUs=392773 lidId=4 pluginRun=xx""".splitlines()
enter, middle, missing, restarted = [dict(zip(COVERAGE_HEADER, r, strict=True)) for r in coverage(windows)]
assert enter['coverage_pct'] == "100.00" and enter['window_busy_pct'] == "8.00" and enter['late_render'] == "FLUSH"
assert middle['coverage_pct'] == "99.36" and middle['overlap_ms'] == "94.023" and middle['window_busy_pct'] == "8.72"
assert not missing['coverage_pct'] and restarted['gpu_status'] == 'MISSING'
combo, = [dict(zip(WARM_HEADER, r, strict=True)) for r in rows(windows, warmup=True)]
assert combo['warm_hinge_set'] == combo['warm_edge'] == 'true' and combo['last_step'] == 'HINGE_SET'
for alternate, expected in [(windows+[windows[3],windows[3]],'AMBIGUOUS'),
                            (windows+[windows[3].replace("139366","0")],"INVALID"),
                            (windows+[windows[3].replace("status=OK","status=LATE")],"LATE")]:
    row = dict(zip(COVERAGE_HEADER, list(coverage(alternate))[-1], strict=True))
    assert row["gpu_status"] == expected and not row["coverage_pct"] and not row["window_busy_ms"]
print("PASS viewer travel and wait rows, exact and partial GPU overlap, guard against restarts, invalid samples and duplicate data")

# A slow HALF wait has its own counter, separate from MID and from travel.
half_window = """t START v1.22.0
t CASE_WAIT_GAP action=OPEN window=HALF status=OK fromBp=5050 toBp=5327 maxGapUs=67961 peakStartUs=449471 peakEndUs=517432 earlyRender=FLUSH earlyEdt=WAITING pluginRun=cold lidId=4
t CASE_GPU action=OPEN lidId=4 pluginRun=cold scope=PLAYER_3D_MAX source=PDH window=MID status=OK readStartUs=225000 readEndUs=380000 gpuBusyUs=5500 counterUs=155000
t CASE_GPU action=OPEN lidId=4 pluginRun=cold scope=PLAYER_3D_MAX source=PDH window=HALF status=OK readStartUs=415000 readEndUs=536000 gpuBusyUs=12100 counterUs=121000
t FIRST_USE route=JEWEL state=BUILD page=PRIMARY queueUs=3800 buildUs=185474 earlyRender=NO_D3D_FRAME earlyEdt=WAITING earlyAtUs=42000 earlyWorker=RUNNABLE lateRender=FLUSH lateEdt=RUNNABLE lateAtUs=116000 lateWorker=BLOCKED hingeSet=ON pluginRun=cold
t CASE_WARM_WAIT pluginRun=cold ticket=2 route=JEWEL page=VIEWER step=HINGE_SET hingeSet=ON state=FOLLOW submitUs=133 observedUs=279931 nextDrawUs=279931 releaseAtUs=5100 earlyRender=FLUSH earlyEdt=WAITING earlyAtUs=41000 lateRender=SWAP lateEdt=RUNNABLE lateAtUs=117000
t START v1.22.0
t FIRST_USE route=JEWEL state=BYPASS step=HINGE_SET hingeSet=OFF poses=3 page=VIEWER n=1/11 pluginRun=second
t CASE_WARM_WAIT pluginRun=second ticket=1 route=JEWEL page=PRIMARY step=ENTRY hingeSet=OFF state=INPUT submitUs=97 observedUs=55555 releaseAtUs=NA earlyRender=NONE lateRender=NONE
t CASE_WARM_WAIT hingeSet=WRONG submitUs=-2 releaseAtUs=unknown observedUs=-7 earlyAtUs=1e6
""".splitlines()
peak, = [dict(zip(COVERAGE_HEADER, r, strict=True)) for r in coverage(half_window)]
assert peak['window'] == 'HALF' and peak['overlap_ms'] == '67.961' and peak['coverage_pct'] == '100.00' and peak['window_busy_pct'] == '10.00'
assert list(coverage(half_window[:3]))[0][COVERAGE_HEADER.index("gpu_status")] == "MISSING"
build, seen, skip, cut, bad = [dict(zip(WARM_HEADER, r, strict=True)) for r in rows(half_window, warmup=True)]
assert build['queue_ms'] == '3.800' and build['build_ms'] == '185.474' and build['early_worker'] == 'RUNNABLE' and build['late_worker'] == 'BLOCKED'
assert seen['hinge_set'] == 'ON' and seen['step'] == 'HINGE_SET' and seen['release_at_ms'] == '5.100'
assert seen['early_render'] == 'FLUSH' and seen['late_edt'] == 'RUNNABLE' and seen['observed_ms'] == seen['next_draw_ms'] == '279.931'
assert skip['run'] == 2 and skip['state'] == 'BYPASS' and skip['hinge_set'] == 'OFF' and skip['progress'] == '1/11' and not skip['ticket']
assert cut['state'] == 'INPUT' and not cut['release_at_ms'] and not cut['next_draw_ms']
assert not any(bad[k] for k in ('submit_ms', 'release_at_ms', 'early_ms', 'observed_ms', 'hinge_set'))
print("PASS HALF overlap, separate MID, warm observations, explicit bypass and interrupted input")

# RC59 derives a thread association only from exact action and time identities.
from case_timing import HINGE_HEADER, hinges
h_start = "t START 1.22.0 Host Binding; trial=A"
h_key = (" action=OPEN status=OK fromBp=4898 toBp=5077 maxGapUs=65510 peakStartUs=470914 "
         "peakEndUs=536425 lidId=4 pluginRun=one")
h_gap = "t CASE_WAIT_GAP" + h_key + " window=HALF earlyRender=FLUSH earlyAtUs=40245 lateRender=NONE"
h_draw = ("t CASE_HINGE" + h_key + " trial=A pair=1 reason=BOTH omitted=0 prevGapUs=9955 nextGapUs=-1 "
          "faceFrom=FRONT spanMilliPxFrom=47909 rimFrom=MESH frontLightFrom=true trayCutFrom=false "
          "faceTo=EDGE spanMilliPxTo=-1 rimTo=NA cdTo=HIT title=ignored")

def read_hinges(*lines):
    return [dict(zip(HINGE_HEADER, record, strict=True)) for record in hinges(lines, 3)]

joined, missing = read_hinges(h_start, h_draw, h_gap, h_start, h_draw)
assert joined['file'] == 3 and joined['run'] == 1 and joined['version'] == "1.22.0"
assert joined['wait_status'] == 'MATCH' and joined['window'] == 'HALF' and joined['early_render'] == 'FLUSH'
assert joined['early_ms'] == "40.245" and joined['gap_ms'] == "65.510" and joined['prev_gap_ms'] == '9.955'
assert joined['span_px_from'] == '47.909' and not joined['span_px_to'] and not joined['next_gap_ms']
assert joined['tray_cut_from'] == "false" and joined['front_light_from'] == "true" and joined['cd_to'] == 'HIT'
assert 'ignored' not in joined.values() and missing['wait_status'] == 'MISSING' and not missing['early_render']
assert read_hinges(h_gap, h_draw, h_gap)[0]['wait_status'] == "AMBIGUOUS"
assert read_hinges(h_draw, h_gap, h_draw)[0]['wait_status'] == "AMBIGUOUS"
for a, b in (("536425", "536426"), ("one", "two"), ("lidId=4", "lidId=9"), ("OPEN", "ENTER"), ("4898", "4899")):
    assert read_hinges(h_gap.replace(a, b), h_draw)[0]["wait_status"] == "MISSING"
assert read_hinges(h_draw.replace("OK", "INTERRUPTED"), h_gap)[0]['wait_status'] == 'INTERRUPTED'
assert read_hinges(h_draw.replace("BOTH", "SWITCH").replace("65510", "10000").replace("536425", "480914"))[0]['wait_status'] == 'FAST'
assert read_hinges(h_draw.replace("one", "/unsafe/path"))[0]['wait_status'] == 'INVALID'
assert read_hinges(h_draw.replace("65510", "65511"), h_gap)[0]["wait_status"] == "MATCH"
assert read_hinges(h_draw.replace("65510", "65512"), h_gap)[0]["wait_status"] == "INVALID"
assert read_hinges(h_draw, h_gap.replace("65510", "65500"))[0]["wait_status"] == "MISSING"
assert list(hinges(half_window)) == []
print("PASS exact timing joins, out-of-order rows, edge-only poses, fast, interrupted and missing samples")
