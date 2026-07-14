// lib/screens/walking_screen.dart
import 'package:flutter/material.dart';

class WalkingScreen extends StatefulWidget {
  const WalkingScreen({Key? key}) : super(key: key);

  @override
  _WalkingScreenState createState() => _WalkingScreenState();
}

class _WalkingScreenState extends State<WalkingScreen> {
  int currentSteps = 0;
  int goalSteps = 10000;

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
                const Text("👟 걷기 만보기", style: TextStyle(color: Color(0xFF00E5FF), fontSize: 20, fontWeight: FontWeight.bold)),
                IconButton(
                  icon: const Icon(Icons.location_on, color: Colors.blueAccent),
                  onPressed: () {
                    // Add memo action
                  },
                )
              ],
            ),
            Card(
              color: Colors.white12,
              child: Padding(
                padding: const EdgeInsets.all(16.0),
                child: Column(
                  children: [
                    const Text("오늘의 걸음 수", style: TextStyle(color: Colors.white70)),
                    Text("$currentSteps", style: const TextStyle(color: Color(0xFF00E5FF), fontSize: 48, fontWeight: FontWeight.bold)),
                    Text("/ $goalSteps 걸음", style: const TextStyle(color: Colors.white)),
                    const SizedBox(height: 16),
                    LinearProgressIndicator(
                      value: currentSteps / goalSteps,
                      backgroundColor: Colors.white30,
                      valueColor: const AlwaysStoppedAnimation<Color>(Color(0xFF00E5FF)),
                    )
                  ],
                ),
              ),
            ),
            const Expanded(
              child: Center(
                child: Text("기록 캘린더 및 경로 맵", style: TextStyle(color: Colors.white)),
              ),
            )
          ],
        ),
      ),
    );
  }
}
