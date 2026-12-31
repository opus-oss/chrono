import 'dart:ui';

import 'package:clock_app/alarm/logic/alarm_isolate.dart';
import 'package:clock_app/alarm/logic/update_alarms.dart';
import 'package:clock_app/alarm/types/alarm.dart';
import 'package:clock_app/common/utils/list_storage.dart';
import 'package:clock_app/developer/logic/logger.dart';
import 'package:clock_app/system/logic/initialize_isolate.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// The single alarm widget runs these in a background isolate, see
/// AlarmSwitch.kt.
Future<void> _run(Future<void> Function() change) async {
  WidgetsFlutterBinding.ensureInitialized();
  try {
    await initializeIsolate();
    await change();
    // Reminder notifications are updated without being awaited.
    await Future.delayed(const Duration(seconds: 1));
  } catch (e) {
    logger.f("Error in alarm widget isolate: ${e.toString()}");
  } finally {
    await const MethodChannel("com.vicolo.chrono/alarm_switch")
        .invokeMethod("done");
  }
}

/// Turns one alarm on or off. [args] holds the alarm's schedule id and "true"
/// or "false".
@pragma('vm:entry-point')
void setAlarmFromWidget(List<String> args) => _run(() async {
      final bool enable = args[1] == "true";
      await updateAlarmById(int.parse(args[0]), (alarm) async {
        if (alarm.isEnabled == enable) return;
        // The same limits the switch in the alarm list has.
        if (enable ? alarm.isFinished : !alarm.canBeDisabled) return;
        await alarm.setIsEnabled(
            enable, "setAlarmFromWidget(): Alarm enable set to $enable");
      });
    });

/// Adds an alarm with the default settings. [args] holds its hour and minute.
@pragma('vm:entry-point')
void addAlarmFromWidget(List<String> args) => _run(() async {
      final List<Alarm> alarms = await loadList("alarms");
      final alarm = Alarm.fromTimeOfDay(
          TimeOfDay(hour: int.parse(args[0]), minute: int.parse(args[1])));
      await alarm.update("addAlarmFromWidget(): Alarm added by widget");
      // New alarms go on top, as in the app.
      await saveList("alarms", [alarm, ...alarms]);
      IsolateNameServer.lookupPortByName(updatePortName)?.send("updateAlarms");
    });
