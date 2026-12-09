import 'package:flutter_test/flutter_test.dart';
import 'package:pdf_master_pro/main.dart';

void main() {
  testWidgets('home shows empty state', (t) async {
    await t.pumpWidget(const PdfMasterApp());
    expect(find.text('PDF Master Pro'), findsOneWidget);
    expect(find.text('Scan'), findsOneWidget);
  });
}
