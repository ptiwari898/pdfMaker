import 'dart:io';
import 'package:path_provider/path_provider.dart';
import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;

class PdfService {
  Future<Directory> _dir() async {
    final base = await getApplicationDocumentsDirectory();
    return Directory('${base.path}/pdfs').create(recursive: true);
  }

  /// One image per page, read one at a time to keep memory low.
  Future<File> imagesToPdf(List<String> imagePaths,
      {PdfPageFormat format = PdfPageFormat.a4}) async {
    final doc = pw.Document();
    for (final p in imagePaths) {
      final img = pw.MemoryImage(await File(p).readAsBytes());
      doc.addPage(pw.Page(
        pageFormat: format,
        build: (_) => pw.Center(child: pw.Image(img, fit: pw.BoxFit.contain)),
      ));
    }
    final dir = await _dir();
    final file = File('${dir.path}/scan_${DateTime.now().millisecondsSinceEpoch}.pdf');
    return file.writeAsBytes(await doc.save());
  }

  Future<List<File>> list() async {
    final files = (await _dir()).listSync().whereType<File>().where((f) => f.path.endsWith('.pdf')).toList();
    files.sort((a, b) => b.lastModifiedSync().compareTo(a.lastModifiedSync()));
    return files;
  }
}
