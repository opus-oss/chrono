import 'package:clock_app/alarm/logic/update_alarms.dart';
import 'package:clock_app/developer/logic/logger.dart';
import 'package:clock_app/system/logic/initialize_isolate.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

/// Turns one alarm on or off. The single alarm widget's switch runs this in a
/// background isolate, see AlarmSwitch.kt. [args] holds the alarm's schedule id
/// and "true" or "false".
@pragma('vm:entry-point')
void setAlarmFromWidget(List<String> args) async {
  WidgetsFlutterBinding.ensureInitialized();
  try {
    await initializeIsolate();
    final bool enable = args[1] == "true";
    await updateAlarmById(int.parse(args[0]), (alarm) async {
      if (alarm.isEnabled == enable) return;
      // The same limits the switch in the alarm list has.
      if (enable ? alarm.isFinished : !alarm.canBeDisabled) return;
      await alarm.setIsEnabled(
          enable, "setAlarmFromWidget(): Alarm enable set to $enable");
    });
    // Reminder notifications are updated without being awaited.
    await Future.delayed(const Duration(seconds: 1));
  } catch (e) {
    logger.f("Error in setAlarmFromWidget isolate: ${e.toString()}");
  } finally {
    await const MethodChannel("com.vicolo.chrono/alarm_switch")
        .invokeMethod("done");
  }
}
