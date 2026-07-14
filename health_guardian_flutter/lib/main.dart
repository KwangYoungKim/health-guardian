import 'package:flutter/material.dart';
import 'screens/alarm_screen.dart';
import 'screens/medication_screen.dart';
import 'screens/hospital_screen.dart';
import 'screens/walking_screen.dart';
import 'screens/memo_screen.dart';
import 'screens/meet_screen.dart';
import 'services/meet_repository.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  // TODO: Initialize Firebase, Local Notifications, AlarmManager, HealthKit etc.
  runApp(const HealthGuardianApp());
}

class HealthGuardianApp extends StatelessWidget {
  const HealthGuardianApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Health Guardian',
      debugShowCheckedModeBanner: false,
      theme: ThemeData.dark().copyWith(
        primaryColor: const Color(0xFF00E5FF),
        scaffoldBackgroundColor: const Color(0xFF0F172A),
        colorScheme: const ColorScheme.dark(
          primary: Color(0xFF00E5FF),
          surface: Color(0x33FFFFFF),
          onSurface: Colors.white,
        ),
      ),
      home: const MainScreen(),
    );
  }
}

class MainScreen extends StatefulWidget {
  const MainScreen({super.key});

  @override
  State<MainScreen> createState() => _MainScreenState();
}

class _MainScreenState extends State<MainScreen> {
  int _selectedIndex = 0;
  
  final List<Widget> _screens = [
    const AlarmScreen(),
    const MedicationScreen(),
    const HospitalScreen(),
    const WalkingScreen(),
    const MemoScreen(),
    MeetScreen(meetRepo: MeetRepository()),
  ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: Container(
        decoration: const BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.topCenter,
            end: Alignment.bottomCenter,
            colors: [Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364)],
          ),
        ),
        child: SafeArea(
          child: _screens[_selectedIndex],
        ),
      ),
      bottomNavigationBar: Theme(
        data: Theme.of(context).copyWith(
          canvasColor: const Color(0xFF1E293B),
        ),
        child: BottomNavigationBar(
          type: BottomNavigationBarType.fixed,
          selectedItemColor: const Color(0xFF00E5FF),
          unselectedItemColor: Colors.grey,
          currentIndex: _selectedIndex,
          onTap: (index) {
            setState(() {
              _selectedIndex = index;
            });
          },
          items: const [
            BottomNavigationBarItem(icon: Text("⏳", style: TextStyle(fontSize: 20)), label: '알람'),
            BottomNavigationBarItem(icon: Text("💊", style: TextStyle(fontSize: 20)), label: '약 복용'),
            BottomNavigationBarItem(icon: Text("🏥", style: TextStyle(fontSize: 20)), label: '병원'),
            BottomNavigationBarItem(icon: Text("👟", style: TextStyle(fontSize: 20)), label: '걷기'),
            BottomNavigationBarItem(icon: Text("📝", style: TextStyle(fontSize: 20)), label: '메모'),
            BottomNavigationBarItem(icon: Text("🤝", style: TextStyle(fontSize: 20)), label: 'Meet'),
          ],
        ),
      ),
    );
  }
}

