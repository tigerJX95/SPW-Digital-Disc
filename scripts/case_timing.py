"""Extract plugin timing fields from cd-sample.log without exporting paths or album names."""
from __future__ import annotations

import argparse
import csv
from pathlib import Path
from decimal import Decimal
import re
import sys


FACE_HEADER = ("file", "run", "version", "line", "plugin_run", "lid_id", "event", "action", "end",
               "packaging", "pattern", "painted", "face_draws", "swing_draws", "first_permille",
               "from_permille", "to_permille", "enter_ms", "second_face_ms", "peak_ms",
               "host_ms", "restore_ms", "after_restore_ms")
DRAG_HEADER = ("file", "run", "version", "line", "packaging", "presses", "starts", "recovered",
               "cancels", "steps", "release_steps", "lit_draws", "first_draws", "max_first_draw_ms",
               "viewport", "excluded", "pre_used", "seen", "used", "invalid", "resync", "used_steps",
               "unowned", "rejected", "motion_draws", "max_motion_ms", "pending")
EARLY_HEADER = ("file", "run", "version", "line", "plugin_run", "lid_id", "event", "action", "status",
                "window", "trial", "visits", "intervals", "from_permille", "to_permille", "gap_ms",
                "callback_ms", "before_ms", "after_ms", "lid_spine_from", "lid_spine_to", "rim_from",
                "rim_to", "shade_from", "shade_to", "mask_from", "mask_to", "cd_from", "cd_to",
                "scope", "source", "target_ms", "window_ms", "counter_ms", "gpu_busy_ms",
                "engines", "max_lag_ms", "max_read_ms", "from_bp", "to_bp", "peak_start_ms", "peak_end_ms",
                "read_start_ms", "read_end_ms", "init_page", "queue_ms", "init_ms",
                "gap_index", "omitted", "early_render", "early_edt", "early_ms", "late_render", "late_edt", "late_ms")
HINGE_COLUMNS = ("file", "run", "version", "line", "plugin_run", "lid_id", "action", "status",
                 "trial", "pair", "omitted", "reason", "from_bp", "to_bp", "peak_start_ms", "peak_end_ms",
                 "gap_ms", "callback_ms", "before_ms", "after_ms", "prev_gap_ms", "next_gap_ms")
HINGE_ENDPOINT = ("face", "span_px", "rim", "tray_cut", "glass_cut", "front_light", "inner_cache",
                  "lid_spine", "lid_edge", "cap", "shade", "spine_print", "tray", "cd")
HINGE_HEADER = HINGE_COLUMNS + tuple(f"{name}_{side}" for side in ("from", "to") for name in HINGE_ENDPOINT) + (
    "wait_status", "window", "early_render", "early_ms", "late_render", "late_ms")
COVERAGE_HEADER = ("file", "run", "version", "plugin_run", "lid_id", "action", "window", "event", "status",
                   "from_bp", "to_bp", "peak_start_ms", "peak_end_ms", "gap_ms", "early_render", "late_render",
                   "gpu_status", "read_start_ms", "read_end_ms", "overlap_ms", "coverage_pct", "window_busy_ms",
                   "window_counter_ms", "window_busy_pct")
WARM_HEADER = ("file", "run", "version", "line", "plugin_run", "lid_id", "event", "case", "action",
               "state", "page", "step", "ticket", "progress", "warm_reveal", "warm_inside",
               "ticket_ms", "record_ms", "next_draw_ms", "dwell_ms", "page_submits", "build_ms", "warm_050", "warm_075",
               "last_step", "last_page", "since_warm_ms", "viewer_warm_paused", "warm_edge", "warm_hinge_set", "poses",
               "hinge_set", "submit_ms", "release_at_ms", "observed_ms", "early_render", "early_edt", "early_ms",
               "late_render", "late_edt", "late_ms", "queue_ms", "early_worker", "late_worker")
RETURN_HEADER = ("file", "run", "version", "line", "lid_id", "event", "aligned", "hold_ms",
                 "max_paint_gap_ms", "max_canvas_ms", "max_host_gap_ms", "bind_ms", "restore_ms",
                 "to_draw_ms", "draw_ms", "total_ms")
EDGE_HEADER = ("file", "run", "version", "line", "plugin_run", "lid_id", "action", "end",
               "packaging", "pattern", "painted", "edge_draws", "pattern_draws", "strip_draws",
               "first_permille", "from_permille", "to_permille", "enter_ms", "inside_ms",
               "host_ms", "leave_ms", "next_ms")
PACING_FIELDS = ("action", "motion", "packaging", "lidId", "occurrence", "end",
                 "displayHz", "initialHz", "modeChanges", "hostHz", "stampHz", "drawHz",
                 "callbacks", "draws", "bridges", "invalidStamps", "firstDrawUs",
                 "hostPeakUs", "drawPeakUs", "hostP50Us", "hostP95Us", "drawP50Us",
                 "drawP95Us", "shortRefUs", "shortLate", "hostLong", "drawLong",
                 "hostBins", "drawBins", "clockPolicy", "timerHeld", "timerCalls", "clockLoss",
                 "trial", "fullPasses", "blockPasses", "coverPasses", "projectionPasses", "printPasses", "trayPasses", "discPasses",
                 "peakFrom", "peakTo", "trayClipPasses", "trayBypassPasses", "hiddenDiscPasses", "blockDiscPasses",
                 "peakClipFrom", "peakClipTo", "squareCdPasses", "liveClipCdPasses", "bakedCdPasses",
                 "cdFallbackPasses", "cdOtherPasses", "peakCdFrom", "peakCdTo",
                 "cdHitPasses", "cdDirectPasses", "peakRasterFrom", "peakRasterTo")
PACING_HEADER = ("file", "run", "version", "line") + PACING_FIELDS
COMPOSE_EVENTS = {"COMPOSE_CLOCK", "COMPOSE_ROTATE", "COMPOSE_MOVE", "COMPOSE_LID",
                  "COMPOSE_STATS", "COMPOSE_FALLBACK", "COMPOSE_CLOCK_FALLBACK",
                  "COMPOSE_CASE", "CASE_WAIT", "CASE_CLOCK", "CASE_CLOCK_FALLBACK", "CASE_BACKEND"}
COMPOSE_HEADER = ("file", "run", "version", "line", "event", "clock", "layers", "mode", "owner",
                  "part", "reason", "lid_id", "host_ticks", "plate_records", "plate_reuse",
                  "lid_records", "lid_reuse", "sleeve_draws", "failures",
                  "cases", "action", "frames", "hinge", "projected", "tray", "mount", "page", "flight",
                  "case_records", "case_reuse", "silent_ms", "wait_gap_ms", "early_render", "early_edt",
                  "early_ms", "late_render", "late_edt", "late_ms", "case_policy", "backend", "packaging")
EVENTS = {
    "TRACK_ENTRY_START", "FIRST_USE", "CASE_LID", "CASE_SPIN_START", "START", "DISC_SETTINGS", "COVER_RETURN_HANDOFF", "PRESENTATION_READY", "VINYL_COLOR", "FIRST_REVEAL_DRAW", "ROTATION_FIRST_DRAW", "ENTRY_TIMING",
    "ORBIT_FIRST_ENTER", "ORBIT_OK", "ORBIT_SLOW", "ORBIT_INTERRUPTED", "DISC_LAYOUT_APPLIED", "COVER_OWNED",
}
TRACK_HEADER = ("file", "run", "version", "line", "fast_pattern", "burst", "rolling_burst",
                "source_wait_ms", "settle_ms", "total_ms")
HEADER = ("file", "run", "revision", "motion", "packaging", "origin", "action", "stage",
          "pattern", "status", "draws", "first_ms", "gap_ms", "canvas_ms", "callback_ms",
          "before_ms", "after_ms", "timer_ms",
          "start_lid", "merged_align", "detach_ms", "hinge_ms", "align_ms", "lift_ms", "move_ms",
          "free_ms", "color_source", "follow_cover", "pattern_transparency",
          "pending_ms", "wake_ms", "wake_posted", "wake_posts",
          "spin_pairs", "spin_first_ms", "spin_max_deg", "spin_gap_deg",
          "spin_visible_ms", "spin_max_interval_ms", "backdrop",
          "tray_from", "tray_to", "edge_draws", "first_edge_ms", "wake_cost_ms", "edt_ms",
          "wake_to_draw_ms", "graphics_api", "early_backing", "first_backing",
          "render_phase", "render_at_ms", "probe_ms", "end_draw_ms", "end_timer", "end_retry",
          "gap_tick_count", "gap_host_count", "lift_from", "lift_to", "disc_from", "disc_to",
          "lift_frames", "lift_cached_frames", "gaps_over_20ms", "entry_gaps_over_25ms", "entry_artwork",
          "last_host_w", "last_host_h", "entry_pattern", "version", "flow", "draw_requests",
          "draw_merged", "orbit_id", "lid_id", "active_gap_ms", "spine_strips", "spine_layers",
          "rim_draws", "source_changes", "track_changes",
          "spine_hidden", "spine_reuse", "title_reuse", "shade_cut", "first_expose_ms", "first_vinyl_ms",
          "occurrence", "last_prep_state", "last_prep_steps", "last_prep_vinyl", "max_follow_ms",
          "last_prep_local", "last_prep_page", "last_prep_step")
LID_HEADER = ("file", "run", "version", "line", "lid_id", "action", "packaging", "phase",
              "elapsed_ms", "target_ms", "ramp_gap_ms", "open_to_spin_ms", "first_step_deg")
SPIN_HEADER = ("file", "run", "version", "line", "action", "packaging", "open_to_spin_ms", "first_step_deg")
PHASE_HEADER = ("file", "run", "version", "orbit_id", "action", "packaging", "pattern",
                "flow", "stage", "band", "slow_count", "gap_ms", "from_permille", "to_permille",
                "before_ms", "after_ms", "callback_ms", "tray_from", "tray_to", "cached",
                "mask_px", "mask_cap", "next_px", "next_cap", "rim", "next_rim",
                "render_phase", "render_at_ms", "probe_ms", "late_phase", "late_at_ms", "late_probe_ms",
                "spine_from", "spine_to", "clip_from", "clip_to", "cd_from", "cd_to")


def cd_state(value):
    return value if value in ("SQUARE", "LIVE_CLIP", "BAKED", "FALLBACK", "OTHER", "NONE", "MIXED", "HIDDEN") else ""


def clip_state(value):
    return value if value in ("NONE", "CUT", "BYPASS") else ""


def token(value):
    return value if value and re.fullmatch("[A-Za-z0-9_]{1,32}", value) else ""


def rows(lines, ordinal=1, phases=False, spin_starts=False, lids=False, tracks=False, compose=False,
         pacing=False, edges=False, faces=False, drags=False, warmup=False, returns=False, early=False, hinge=False):
    clock = layers = cases = policy = backend = case_stock = ""
    run = orbit_id = 0
    occurrences, prepared = {}, {}
    last_ticket = None
    entry_id = ""
    version = entry_flow = ""
    artwork = host_w = host_h = configured = ""
    color_source = follow = transparency = pending_transparency = ""
    revision = motion = packaging = origin = pattern = ""
    for line_no, line in enumerate(lines, 1):
        parts = line.strip().split(maxsplit=2)
        if len(parts) != 3:
            continue
        if hinge:
            if parts[1] not in ("START", "CASE_HINGE", "CASE_WAIT_GAP"):
                continue
        elif early:
            if parts[1] not in ("START", "CASE_EARLY", "CASE_RANGE", "CASE_GPU", "CASE_GPU_INIT", "CASE_WAIT_GAP"):
                continue
        elif warmup:
            if parts[1] not in ("START", "CASE_DWELL", "FIRST_USE", "CASE_WARM_WAIT"):
                continue
        elif returns:
            if parts[1] not in ("START", "COVER_RETURN_HANDOFF", "CASE_PRIMARY_DRAW"):
                continue
        elif faces:
            if parts[1] not in ("START", "CASE_FACE", "CASE_FACE_NEXT"):
                continue
        elif drags:
            if parts[1] not in ("START", "ORBIT_INPUT"):
                continue
        elif edges:
            if parts[1] not in ("START", "CASE_EDGE"):
                continue
        elif pacing:
            if parts[1] not in ("START", "FRAME_PACING"):
                continue
        elif compose:
            if parts[1] != "START" and parts[1] not in COMPOSE_EVENTS:
                continue
        elif parts[1] not in EVENTS and parts[1] != "CASE_PHASE":
            continue
        event, payload = parts[1:]
        fields = dict(re.findall(r"(?:^|\s)([a-zA-Z0-9_]+)=([^;\s]+)", payload))

        def field(key):
            return token(fields.get(key))

        def milli(key):
            n = fields.get(key, "")
            return f"{int(n)/1000:.3f}" if re.fullmatch("[0-9]{1,15}", n) else ""

        def dimension(key):
            n = fields.get(key, "")
            return n if re.fullmatch(r"[0-9]{1,6}(?:\.[0-9]{1,6})?", n) else ""

        def count(key):
            v = fields.get(key, "")
            return v if re.fullmatch("[0-9]{1,18}", v) else ""

        def flag(key):
            v = fields.get(key, "")
            return v if v in ("true", "false") else ""

        if hinge and event != "START":
            if field("action") != "OPEN":
                continue
            def endpoint(side):
                return (field("face"+side), milli("spanMilliPx"+side), field("rim"+side),
                        flag("trayCut"+side), flag("glassCut"+side), flag("frontLight"+side),
                        flag("innerCache"+side), flag("lidSpine"+side), flag("lidEdge"+side), flag("cap"+side),
                        flag("shade"+side), flag("spinePrint"+side), field("tray"+side), field("cd"+side))
            common = (ordinal, run, version, line_no, field("pluginRun"), count("lidId"), field("action"),
                      field("status"), field("trial"), count("pair"), count("omitted"), field("reason"),
                      count("fromBp"), count("toBp"), milli("peakStartUs"), milli("peakEndUs"),
                      milli("maxGapUs"), milli("gapHostCallbackUs"), milli("beforeGapUs"), milli("afterGapUs"),
                      milli("prevGapUs"), milli("nextGapUs"))
            tail = ((field("window"), field("earlyRender"), milli("earlyAtUs"), field("lateRender"), milli("lateAtUs"))
                    if event == "CASE_WAIT_GAP" else endpoint("From") + endpoint("To"))
            yield event, common, tail
            continue
        if early and event != "START":
            trusted = (event == "CASE_GPU" and field("status") == "OK"
                       and field("scope") == "PLAYER_3D_MAX" and field("source") == "PDH")
            def raster(key):
                value = field(key)
                return value if value in ("NONE", "HIT", "DIRECT") else ""
            yield (ordinal, run, version, line_no, field("pluginRun"), count("lidId"), event,
                   field("action"), field("status"), field("window"), field("trial"),
                   count("visits"), count("intervals"), count("fromPm"), count("toPm"),
                   milli("maxGapUs"), milli("gapHostCallbackUs"), milli("beforeGapUs"),
                   milli("afterGapUs"), flag("lidSpineFrom"), flag("lidSpineTo"), flag("rimFrom"),
                   flag("rimTo"), flag("shadeFrom"), flag("shadeTo"), count("maskFrom"), count("maskTo"),
                   raster("cdFrom"), raster("cdTo"), field("scope"), field("source"),
                   milli("targetUs"), milli("windowUs"), milli("counterUs"),
                   milli("gpuBusyUs") if trusted else "", count("engines"), milli("maxLagUs"), milli("maxReadUs"),
                   count("fromBp"), count("toBp"), milli("peakStartUs"), milli("peakEndUs"),
                   milli("readStartUs"), milli("readEndUs"), field("page"), milli("queueUs"), milli("initUs"),
                   count("gapIndex"), count("omitted"), field("earlyRender"), field("earlyEdt"), milli("earlyAtUs"),
                   field("lateRender"), field("lateEdt"), milli("lateAtUs"))
            continue
        if warmup and event != "START":
            progress = fields.get("warm", fields.get("n", ""))
            if not re.fullmatch("[0-9]{1,3}/[0-9]{1,3}", progress):
                progress = ""
            yield (ordinal, run, version, line_no, field("pluginRun"), count("lidId"), event,
                   field("packaging") or field("route"), field("action"), field("state"), field("page"),
                   field("step"), count("ticket"), progress, flag("warmReveal"), flag("warmInside"),
                   milli("ticketUs"), milli("recordUs"), milli("nextDrawUs"), milli("dwellUs"),
                   count("pageSubmits"), milli("buildUs"), flag("warm050"), flag("warm075"),
                   field("lastWarmStep"), field("lastWarmPage"), milli("sinceWarmUs"), flag("viewerWarmPaused"),
                   flag("warmEdge"), flag("warmHingeSet"), count("poses"),
                   field("hingeSet") if field("hingeSet") in ("ON", "OFF", "NA") else "",
                   milli("submitUs"), milli("releaseAtUs"), milli("observedUs"),
                   field("earlyRender"), field("earlyEdt"), milli("earlyAtUs"),
                   field("lateRender"), field("lateEdt"), milli("lateAtUs"),
                   milli("queueUs"), field("earlyWorker"), field("lateWorker"))
            continue
        if returns and event != "START":
            # Keep unmatched rows. A return may be interrupted, or start in the previous log.
            yield (ordinal, run, version, line_no, count("lidId"), event, flag("aligned"), count("holdMs"),
                   milli("maxPaintGapUs"), milli("maxCanvasUs"), milli("maxHostGapUs"),
                   milli("bindUs"), milli("restoreUs"), milli("toDrawUs"), milli("drawUs"), milli("totalUs"))
            continue
        if faces and event in ("CASE_FACE", "CASE_FACE_NEXT"):
            follow = event == "CASE_FACE_NEXT"
            yield (ordinal, run, version, line_no, field("pluginRun"), count("lidId"), event, field("action"),
                   field("end"), field("packaging"), field("pattern"), field("painted"), count("faceDraws"),
                   count("swingDraws"), count("firstPm"), count("fromPm"), count("toPm"), milli("enterUs"),
                   "" if follow else milli("nextUs"), milli("peakUs"), milli("hostUs"), milli("restoreUs"),
                   milli("nextUs") if follow else "")
            continue

        if drags and event == "ORBIT_INPUT":
            yield (ordinal, run, version, line_no, field("packaging"), count("presses"), count("starts"),
                   count("recovered"), count("cancels"), count("steps"), count("releaseSteps"),
                   count("litDraws"), count("firstDraws"), milli("maxFirstDrawUs"), count("viewport"),
                   count("excluded"), count("preUsed"), count("seen"), count("used"), count("invalid"),
                   count("resync"), count("usedSteps"), count("unowned"), count("rejected"),
                   count("motionDraws"), milli("maxMotionUs"), count("pending"))
            continue

        if edges and event == "CASE_EDGE":
            yield (ordinal, run, version, line_no, field("pluginRun"), count("lidId"), field("action"),
                   field("end"), field("packaging"), field("pattern"), field("painted"),
                   count("edgeDraws"), count("patternDraws"), count("stripDraws"),
                   count("firstPm"), count("fromPm"), count("toPm"), milli("enterUs"), milli("insideUs"),
                   milli("hostUs"), milli("leaveUs"), milli("nextUs"))
            continue

        if pacing and event == "FRAME_PACING":
            def number_or_bins(key):
                value = fields.get(key, "")
                if key == "trial":
                    return value if value in ("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L") else ""
                if key in ("fullPasses", "blockPasses", "coverPasses", "projectionPasses", "printPasses", "trayPasses", "discPasses",
                           "trayClipPasses", "trayBypassPasses", "hiddenDiscPasses", "blockDiscPasses",
                           "squareCdPasses", "liveClipCdPasses", "bakedCdPasses", "cdFallbackPasses", "cdOtherPasses", "cdHitPasses", "cdDirectPasses"):
                    return count(key)
                if key in ("peakRasterFrom", "peakRasterTo"):
                    return value if value in ("NONE", "HIT", "DIRECT") else ""
                if key in ("peakCdFrom", "peakCdTo"):
                    return cd_state(value)
                if key in ("peakClipFrom", "peakClipTo"):
                    return clip_state(value)
                if key in ("action", "motion", "packaging", "end", "clockPolicy", "clockLoss", "peakFrom", "peakTo"):
                    return token(value)
                if key.endswith("Bins"):
                    return value if re.fullmatch(r"[0-9]{1,9}(?:/[0-9]{1,9}){6}", value) else ""
                if value == "NA" or (key == "firstDrawUs" and value == "-1"):
                    return ""
                return value if re.fullmatch(r"[0-9]{1,18}(?:[.][0-9]{1,6})?", value) else ""

            yield (ordinal, run, version, line_no, *(number_or_bins(k) for k in PACING_FIELDS))
            continue

        if compose and event != "START":
            if event == "CASE_BACKEND":
                backend, case_stock = field("api"), field("packaging")

            def counter(name, alternate=""):
                value = fields.get(name, fields.get(alternate, ""))
                return value if re.fullmatch("[0-9]{1,18}", value) else ""

            yield (ordinal, run, version, line_no, event, clock, layers, field("mode"), field("owner"),
                   field("part"), field("reason"), counter("lidId"), counter("hostTicks", "ticks"),
                   counter("plateRecords"), counter("plateReuse"), counter("lidRecords"),
                   counter("lidReuse"), counter("sleeveDraws"), counter("failures"),
                   cases, field("action"), counter("frames"), counter("hinge"), counter("projected"),
                   counter("tray"), counter("mount"), counter("page"), counter("flight"),
                   counter("records") if event == "COMPOSE_CASE" else "",
                   counter("reuse") if event == "COMPOSE_CASE" else "", milli("silentUs"), milli("gapUs"),
                   field("earlyRender"), field("earlyEdt"), milli("earlyAtUs"),
                   field("lateRender"), field("lateEdt"), milli("lateAtUs"), field("policy") or policy, backend, case_stock)
            continue

        if event == "TRACK_ENTRY_START":
            if tracks:
                yield (ordinal, run, version, line_no, field("fastPattern"), field("burst"),
                       field("rollingBurst"), milli("sourceWaitUs"), milli("settleUs"), milli("totalUs"))
            continue
        if tracks and event != "START":
            continue
        lid_id = fields.get("lidId", "")
        if not re.fullmatch(r"[1-9][0-9]{0,17}", lid_id):
            lid_id = ""
        if event == "FIRST_USE":
            # These events describe what was submitted, not what the driver
            # compiled. Keep step counts and following draws distinct.
            route, state = field("route"), field("state")
            ticket = field("ticket")
            if state == "FOLLOW":
                if last_ticket and last_ticket[0] == ticket and milli("nextDrawUs"):
                    row = last_ticket[1]
                    row[3] = f"{max(float(row[3] or 0), float(milli('nextDrawUs'))):.3f}"
                    last_ticket = None
            elif route in ("ROLLING", "JEWEL", "GATEFOLD"):
                if state == "QUEUED" or route not in prepared:
                    prepared[route] = [state, field("resumeAt"), field("vinyl"), "", field("local"), "", ""]
                row = prepared[route]
                row[0] = state
                if state == "SUBMIT":
                    row[5:] = [field("page"), field("step")]
                    count = fields.get("n", "")
                    if re.fullmatch(r"[0-9]{1,3}/[0-9]{1,3}", count):
                        row[1] = count.split("/")[0]
                    last_ticket = (ticket, row) if ticket else None
                elif field("parts"):
                    row[1] = field("parts")
            continue
        if event == "CASE_LID":
            if lids:
                yield (ordinal, run, version, line_no, lid_id, field("action"), field("packaging"),
                       field("phase"), milli("ageUs"), milli("targetUs"), milli("maxGapUs"), "", "")
            continue
        # Standalone opens can finish before spin, while a pickup can
        # continue after spin. Never infer the orbit ID from line order.
        if event == "CASE_SPIN_START":
            if lids:
                yield (ordinal, run, version, line_no, lid_id, field("action"), field("packaging"),
                       "FIRST_STEP", "", "", "", milli("gapUs"), milli("stepMilliDeg"))
            elif spin_starts:
                yield (ordinal, run, version, line_no, field("action"), field("packaging"),
                       milli("gapUs"), milli("stepMilliDeg"))
            continue
        if (spin_starts or lids) and event != "START":
            continue
        flow = field("flow")
        if flow not in ("ON", "OFF", "UNKNOWN"):
            flow = ""
        if event == "CASE_PHASE":
            if phases:
                yield (ordinal, run, version, orbit_id, field("action"), field("packaging"), field("pattern"),
                       flow, field("gapStage"), field("band"), field("slowCount"), milli("maxGapUs"),
                       field("fromPm"), field("toPm"), milli("beforeGapUs"), milli("afterGapUs"),
                       milli("gapHostCallbackUs"), field("gapTrayFrom"), field("gapTrayTo"), field("cached"),
                       field("maskPx"), field("maskCap"), field("nextPx"), field("nextCap"),
                       field("rim"), field("nextRim"), field("renderPhase"), milli("renderAtUs"),
                       milli("renderCostUs"), field("latePhase"), milli("lateAtUs"), milli("lateCostUs"),
                       field("spineFrom"), field("spineTo"),
                       clip_state(field("clipFrom")), clip_state(field("clipTo")),
                       cd_state(field("cdFrom")), cd_state(field("cdTo")))
            continue
        if event in ("START", "PRESENTATION_READY", "DISC_LAYOUT_APPLIED"):
            artwork = host_w = host_h = configured = ""
        if event not in ("START", "DISC_SETTINGS"):
            pending_transparency = ""
        if event == "START":
            run += 1
            occurrences.clear()
            prepared.clear()
            last_ticket = None
            entry_flow = entry_id = ""
            orbit_id = 0
            matched = re.match(r"v?([0-9]{1,5}[.][0-9]{1,5}[.][0-9]{1,5}(?:-(?:RC|test[.])[0-9]{1,5})?)(?:[ ;]|$)", payload)
            version = matched.group(1) if matched else ""
            clock, layers, cases = field("composeClock"), field("composeLayers"), field("composeCases")
            policy = field("caseClock")
            backend = case_stock = ""
            revision = field("rc15Revision")
            transparency, pending_transparency = pending_transparency, ""
            motion = packaging = origin = pattern = ""
            color_source = follow = ""
        elif event == "COVER_OWNED":
            host_w, host_h = dimension("hostW"), dimension("hostH")
        elif event == "DISC_SETTINGS":
            transparency = pending_transparency = field("patternTransparency")
            color_source = follow = ""
        elif event in ("PRESENTATION_READY", "DISC_LAYOUT_APPLIED"):
            if event == "PRESENTATION_READY":
                entry_flow = flow
            entry_id = lid_id if event == "PRESENTATION_READY" else ""
            motion, packaging = field("motion"), field("packaging")
            origin, pattern = field("from"), ""
            color_source = follow = ""
        elif event in ("VINYL_COLOR", "FIRST_REVEAL_DRAW", "ROTATION_FIRST_DRAW"):
            pattern = field("pattern")
            if event == "FIRST_REVEAL_DRAW":
                artwork = field("artwork")
            if event == "VINYL_COLOR":
                configured = pattern
                color_source, follow = field("source"), field("followCover")
        else:
            orbit = event.startswith("ORBIT_")
            if orbit:
                orbit_id += 1
            if phases:
                continue
            entry = event == "ENTRY_TIMING"
            returning = event == "COVER_RETURN_HANDOFF"
            mode = field("motion") or motion
            stock = field("packaging") or packaging
            # A remembered case choice has no bearing on a flat entry.
            if (entry or returning) and mode in ("CLASSIC", "ROLLING"):
                stock = ""
            action = "RETURN" if returning else "ENTRY" if entry else field("action")
            route = stock if stock else mode
            # Compare like routes only. A pickup from closed and a pickup
            # from open do not share a trajectory. Truncated files may lack START.
            attempt = (mode, stock, action, (field("from") or origin) if (entry or returning) else "", field("startLid"))
            occurrences[attempt] = occurrences.get(attempt, 0) + 1
            count = occurrences[attempt] if run and action else ""
            prep = prepared.get(route, ("",) * 7)
            yield (ordinal, run, revision, mode, stock, field("from") or origin,
                   action, field("gapPhase" if entry else "gapStage"),
                   field("pattern") or pattern, event, field("draws"),
                   milli("firstPaintAfterUs" if entry else "firstUs"), milli("maxPaintGapUs" if entry or returning else "maxGapUs"),
                   milli("maxCanvasUs"), milli("gapHostCallbackUs"), milli("beforeGapUs"), milli("afterGapUs"),
                   milli("gapTimerIntervalUs"), field("startLid"), field("mergedAlign"),
                   milli("detachUs"), milli("hingeGapUs"), milli("alignGapUs"), milli("liftGapUs"), milli("moveGapUs"),
                   milli("freeGapUs"), color_source, follow, transparency,
                   milli("gapPendingUs"), milli("gapWakeUs"), field("gapWakePosted"), field("wakePosts"),
                   field("spinPairs"), milli("spinFirstUs"), milli("spinMaxMilliDeg"), milli("spinGapMilliDeg"),
                   milli("spinVisibleUs"), milli("spinMaxIntervalUs"), field("backdrop"),
                   field("gapTrayFrom"), field("gapTrayTo"), field("edgeDraws"), milli("firstEdgeUs"),
                   milli("gapWakeCostUs"), milli("gapEdtUs"), milli("gapWakeToDrawUs"), field("gapApi"), field("earlyBacking"), field("firstBacking"),
                   field("gapRenderPhase"), milli("gapRenderAtUs"), milli("gapProbeUs"), milli("endDrawUs"),
                   field("endTimer"), field("endRetry"), field("gapTimerTicks"), field("gapHostFrames"),
                   field("liftFrom"), field("liftTo"), field("discFrom"), field("discTo"), field("liftFrames"),
                   field("liftCachedFrames"), field("gaps20ms"), field("paintGaps25ms"), artwork, host_w, host_h, configured,
                   version, flow or (entry_flow if entry else ""), field("drawRequests"), field("drawMerged"),
                   orbit_id if orbit else "", lid_id or (entry_id if entry else ""), milli("activeGapUs"),
                   field("spineStrips"), field("spineLayers"), field("rimDraws"),
                   field("sourceChanges"), field("trackChanges"), field("spineHidden"),
                   field("spineReuse"), field("titleReuse"), field("shadeCut"),
                   milli("firstExposeUs"), milli("firstVinylAtUs"), count, *prep)


def coverage(lines, ordinal=1):
    """Join asynchronous samples only within one file, session, action and window.
    A busy time describes the whole counter interval even for partial overlap.
    Never estimate per-frame time or treat missing/duplicate readings as idle.
    """
    gaps, counters = [], {}
    for raw in rows(lines, ordinal, early=True):
        item = dict(zip(EARLY_HEADER, raw, strict=True))
        key = tuple(item[k] for k in ("run", "plugin_run", "lid_id", "action", "window"))
        if item["event"] == "CASE_GPU" and all(key[1:]):
            counters[key] = item if key not in counters else {"status": "AMBIGUOUS"}
        elif item["event"] in ("CASE_RANGE", "CASE_WAIT_GAP"):
            gaps.append((key, item))
    for key, gap in gaps:
        gpu = counters.get(key, {})
        status = gpu.get("status") or "MISSING"
        start, end = gpu.get("read_start_ms", ""), gpu.get("read_end_ms", "")
        busy, counter = gpu.get("gpu_busy_ms", ""), gpu.get("counter_ms", "")
        left, right = gap["peak_start_ms"], gap["peak_end_ms"]
        overlap = fraction = ratio = ""
        if status == "OK":
            if not all((busy, counter, start, end)) or Decimal(counter) <= 0 or Decimal(busy) > Decimal(counter) or Decimal(end) <= Decimal(start):
                status = "INVALID"
            elif gap["status"] == "OK" and left and right and Decimal(right) > Decimal(left):
                total = Decimal(right) - Decimal(left)
                shared = max(Decimal(0), min(Decimal(end), Decimal(right)) - max(Decimal(start), Decimal(left)))
                overlap = f"{shared:.3f}"
                fraction = f"{100 * shared / total:.2f}"
                ratio = f"{100 * Decimal(busy) / Decimal(counter):.2f}"
        if not ratio:
            busy = counter = ""
        yield tuple(gap[k] for k in COVERAGE_HEADER[:16]) + (status, start, end, overlap, fraction, busy, counter, ratio)


def hinges(lines, ordinal=1):
    """Only pair exact same-action intervals. An unmatched window has no thread attribution."""
    pairs, waits, seen = [], {}, set()
    for event, common, tail in rows(lines, ordinal, hinge=True):
        item = dict(zip(HINGE_COLUMNS, common, strict=True))
        key = tuple(item[k] for k in ("file", "run", "plugin_run", "lid_id", "action", "from_bp", "to_bp",
                                       "peak_start_ms", "peak_end_ms"))
        # Exact endpoints identify the interval. Flooring two timestamps
        # separately can add one microsecond vs flooring their difference.
        valid = (all(key[2:]) and item["gap_ms"] and Decimal(item["gap_ms"]) > 0 and
                 Decimal(0) <= (Decimal(item["peak_end_ms"]) - Decimal(item["peak_start_ms"])
                                - Decimal(item["gap_ms"])) <= Decimal("0.001"))
        if event == "CASE_WAIT_GAP":
            if item["status"] == "OK" and valid:
                waits[key] = tail if key not in waits else None
            continue
        pairs.append((key, item, common, tail, valid))
        if key in seen:
            waits[key] = None
        seen.add(key)
    for key, item, common, tail, valid in pairs:
        if item["status"] == "INTERRUPTED":
            state = "INTERRUPTED"
        elif item["status"] != "OK" or not valid:
            state = "INVALID"
        elif key in waits:
            state = "MATCH" if waits[key] else "AMBIGUOUS"
        else:
            state = "FAST" if item["reason"] == "SWITCH" else "MISSING"
        yield common + tail + (state,) + (waits[key] if state == "MATCH" else ("",)*5)


def main():
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("logs", nargs="+", type=Path)
    view = args.add_mutually_exclusive_group()
    view.add_argument("--lids", action="store_true", help="Lid milestones, release, first observed step and ramp gap")
    view.add_argument("--spin-starts", action="store_true", help="Only observed rotation starts after a fully open draw")
    view.add_argument("--phases", action="store_true", help="Only slow stage peaks, joined by file, run and orbit_id")
    view.add_argument("--early", action="store_true", help="Viewer travel, hinge gaps, waits and player 3D engine windows (RC55+)")
    view.add_argument("--hinge", action="store_true", help="Full transparent-case hinge transitions and exact wait matches (RC59+)")
    view.add_argument("--coverage", action="store_true", help="Overlap of measured gaps with matching GPU reads (RC56+)")
    view.add_argument("--faces", action="store_true", help="Patterned tray faces and the next natural draw after restoring the guard")
    view.add_argument("--drags", action="store_true", help="Press, first-delta and Canvas counts on viewer exit")
    view.add_argument("--warmup", action="store_true", help="Warmup submissions, bypasses, thread observations and coverage before clicks")
    view.add_argument("--returns", action="store_true", help="Cover handoff and first primary draw by lid ID")
    view.add_argument("--edges", action="store_true", help="Projected vinyl edge intervals, including fast openings and interrupted actions")
    view.add_argument("--pacing", action="store_true", help="Display mode, host callbacks and Canvas gap distributions")
    view.add_argument("--compose", action="store_true", help="Host frame ownership, layer activity and fallback events")
    view.add_argument("--tracks", action="store_true", help="Source and stability waits before a track starts")
    options = args.parse_args()
    writer = csv.writer(sys.stdout, lineterminator="\n")
    if options.coverage or options.hinge:
        reader, header = (hinges, HINGE_HEADER) if options.hinge else (coverage, COVERAGE_HEADER)
        writer.writerow(header)
        for i, path in enumerate(options.logs, 1):
            with path.open(encoding="utf-8-sig", errors="replace") as source:
                writer.writerows(reader(source, i))
        return
    views = dict(early=EARLY_HEADER, faces=FACE_HEADER, drags=DRAG_HEADER, warmup=WARM_HEADER, returns=RETURN_HEADER,
                 edges=EDGE_HEADER, pacing=PACING_HEADER, compose=COMPOSE_HEADER, tracks=TRACK_HEADER,
                 lids=LID_HEADER, spin_starts=SPIN_HEADER, phases=PHASE_HEADER)
    selected = {key: True for key in views if getattr(options, key)}
    writer.writerow(views[next(iter(selected))] if selected else HEADER)
    for i, path in enumerate(options.logs, 1):
        with path.open(encoding="utf-8-sig", errors="replace") as source:
            writer.writerows(rows(source, i, **selected))


if __name__ == "__main__":
    main()
