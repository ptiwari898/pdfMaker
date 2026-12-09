import 'package:flutter/material.dart';
import 'screens/home_screen.dart';

void main() => runApp(const PdfMasterApp());

class PdfMasterApp extends StatelessWidget {
  const PdfMasterApp({super.key});

  @override
  Widget build(BuildContext context) => MaterialApp(
        title: 'PDF Master Pro',
        theme: ThemeData(colorSchemeSeed: Colors.red, useMaterial3: true),
        home: const HomeScreen(),
      );
}
