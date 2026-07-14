// lib/screens/medication_screen.dart
import 'package:flutter/material.dart';

class MedicationScreen extends StatefulWidget {
  const MedicationScreen({Key? key}) : super(key: key);

  @override
  _MedicationScreenState createState() => _MedicationScreenState();
}

class _MedicationScreenState extends State<MedicationScreen> {
  int selectedTab = 0;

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
                const Text("💊 약 복용 관리", style: TextStyle(color: Color(0xFF00E5FF), fontSize: 18, fontWeight: FontWeight.bold)),
                IconButton(
                  icon: const Icon(Icons.add, color: Color(0xFF00E5FF)),
                  onPressed: () {
                    // Show add dialog
                  },
                )
              ],
            ),
            Row(
              children: [
                TextButton(onPressed: () => setState(() => selectedTab = 0), child: Text("오늘 현황", style: TextStyle(color: selectedTab == 0 ? const Color(0xFF00E5FF) : Colors.white70))),
                TextButton(onPressed: () => setState(() => selectedTab = 1), child: Text("월간 캘린더", style: TextStyle(color: selectedTab == 1 ? const Color(0xFF00E5FF) : Colors.white70))),
              ],
            ),
            Expanded(
              child: Center(
                child: Text(selectedTab == 0 ? "오늘 약 복용 목록" : "월간 캘린더 화면", style: const TextStyle(color: Colors.white)),
              ),
            )
          ],
        ),
      ),
    );
  }
}
