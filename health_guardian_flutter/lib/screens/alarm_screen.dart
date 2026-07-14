// lib/screens/alarm_screen.dart
import 'package:flutter/material.dart';
import '../services/alarm_repository.dart';

class AlarmScreen extends StatefulWidget {
  const AlarmScreen({Key? key}) : super(key: key);

  @override
  _AlarmScreenState createState() => _AlarmScreenState();
}

class _AlarmScreenState extends State<AlarmScreen> {
  final AlarmRepository repo = AlarmRepository();
  List<AlarmItem> alarms = [];
  bool showAddAlarmCard = false;
  final TextEditingController _titleController = TextEditingController();
  final TextEditingController _minuteController = TextEditingController();

  @override
  void initState() {
    super.initState();
    _loadAlarms();
  }

  Future<void> _loadAlarms() async {
    final loaded = await repo.getAlarms();
    setState(() {
      alarms = loaded;
    });
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF0F172A),
      body: Padding(
        padding: const EdgeInsets.all(16.0),
        child: Column(
          children: [
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                const Text("다중알람", style: TextStyle(color: Color(0xFF00E5FF), fontSize: 20, fontWeight: FontWeight.bold)),
                Row(
                  children: [
                    IconButton(
                      icon: Icon(showAddAlarmCard ? Icons.visibility : Icons.visibility_off, color: Colors.white),
                      onPressed: () {
                        setState(() {
                          showAddAlarmCard = !showAddAlarmCard;
                        });
                      },
                    ),
                  ],
                )
              ],
            ),
            if (showAddAlarmCard)
              Card(
                color: Colors.white12,
                child: Padding(
                  padding: const EdgeInsets.all(16.0),
                  child: Column(
                    children: [
                      TextField(
                        controller: _titleController,
                        style: const TextStyle(color: Colors.white),
                        decoration: const InputDecoration(labelText: "알람 제목", labelStyle: TextStyle(color: Colors.white70)),
                      ),
                      TextField(
                        controller: _minuteController,
                        keyboardType: TextInputType.number,
                        style: const TextStyle(color: Colors.white),
                        decoration: const InputDecoration(labelText: "알람 추가 (분)", labelStyle: TextStyle(color: Colors.white70)),
                      ),
                      const SizedBox(height: 16),
                      ElevatedButton(
                        onPressed: () async {
                          final mins = int.tryParse(_minuteController.text);
                          if (mins != null && mins > 0) {
                            final alarm = AlarmItem(
                              id: DateTime.now().millisecondsSinceEpoch,
                              intervalMinutes: mins,
                              nextTriggerTimeMillis: DateTime.now().millisecondsSinceEpoch + (mins * 60000),
                              title: _titleController.text,
                            );
                            await repo.addAlarm(alarm);
                            _titleController.clear();
                            _minuteController.clear();
                            setState(() {
                              showAddAlarmCard = false;
                            });
                            _loadAlarms();
                          }
                        },
                        child: const Text("알람 추가"),
                      )
                    ],
                  ),
                ),
              ),
            Expanded(
              child: ListView.builder(
                itemCount: alarms.length,
                itemBuilder: (context, index) {
                  final alarm = alarms[index];
                  return Card(
                    color: Colors.white12,
                    child: ListTile(
                      title: Text(alarm.title.isNotEmpty ? "[${alarm.title}] ${alarm.intervalMinutes}분 알람" : "${alarm.intervalMinutes}분 알람", style: const TextStyle(color: Colors.white)),
                      subtitle: Text("남은 시간: ${alarm.intervalMinutes}분", style: const TextStyle(color: Colors.white70)),
                      trailing: IconButton(
                        icon: const Icon(Icons.delete, color: Colors.redAccent),
                        onPressed: () async {
                          await repo.removeAlarm(alarm.id);
                          _loadAlarms();
                        },
                      ),
                    ),
                  );
                },
              ),
            )
          ],
        ),
      ),
    );
  }
}
