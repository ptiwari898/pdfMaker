import 'dart:io';
import 'package:path_provider/path_provider.dart';
import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;
import 'ocr_service.dart';

class PdfService {
  Future<Directory> _dir() async {
    final base = await getApplicationDocumentsDirectory();
    return Directory('${base.path}/pdfs').create(recursive: true);
  }

  /// One image per page. With [ocr] (one entry per image) the pages get an invisible, searchable text layer.
  Future<pw.Document> buildDocument(List<String> imagePaths,
      {PdfPageFormat format = PdfPageFormat.a4, List<OcrPage>? ocr, bool compress = true}) async {
    final doc = pw.Document(compress: compress);
    final page = PdfPageFormat(format.width, format.height); // no margins: text boxes map 1:1 onto the image
    for (var i = 0; i < imagePaths.length; i++) {
      final img = pw.MemoryImage(await File(imagePaths[i]).readAsBytes());
      final o = ocr?[i];
      doc.addPage(pw.Page(
        pageFormat: page,
        build: (_) {
          final children = <pw.Widget>[pw.Center(child: pw.Image(img, fit: pw.BoxFit.contain))];
          if (o != null && o.size.width > 0 && o.size.height > 0) {
            final s = [page.width / o.size.width, page.height / o.size.height].reduce((a, b) => a < b ? a : b);
            final dx = (page.width - o.size.width * s) / 2, dy = (page.height - o.size.height * s) / 2;
            for (final l in o.lines) {
              final t = l.text.replaceAll(RegExp(r'[^\x20-\x7E\u00A0-\u00FF]'), '');
              if (t.trim().isEmpty) continue;
              children.add(pw.Positioned(
                left: dx + l.box.left * s,
                top: dy + l.box.top * s,
                child: pw.Text(t,
                    softWrap: false,
                    style: pw.TextStyle(
                        fontSize: l.box.height * s * 0.8, renderingMode: PdfTextRenderingMode.invisible)),
              ));
            }
          }
          return pw.Stack(fit: pw.StackFit.expand, children: children);
        },
      ));
    }
    return doc;
  }

  Future<File> imagesToPdf(List<String> imagePaths, {List<OcrPage>? ocr}) async {
    final doc = await buildDocument(imagePaths, ocr: ocr);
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
