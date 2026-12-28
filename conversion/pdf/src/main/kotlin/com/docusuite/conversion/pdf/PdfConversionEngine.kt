package com.docusuite.conversion.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.docusuite.conversion.text.TextTransformer
import com.docusuite.core.common.Formatters
import com.docusuite.core.error.AppError
import com.docusuite.core.error.AppException
import com.docusuite.core.error.ErrorCode
import com.docusuite.core.file.OutputSaver
import com.docusuite.core.file.SafFileInspector
import com.docusuite.core.file.TempFileManager
import com.docusuite.core.security.FilenameSanitizer
import com.docusuite.domain.engine.ConversionEngine
import com.docusuite.domain.model.CompressionLevel
import com.docusuite.domain.model.ConversionOptions
import com.docusuite.domain.model.ConversionProgress
import com.docusuite.domain.model.ConversionRequest
import com.docusuite.domain.model.ConversionResult
import com.docusuite.domain.model.FileFormat
import com.docusuite.domain.model.OutputArtifact
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.font.encoding.WinAnsiEncoding
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.roundToInt

data class PdfMetadataInfo(
    val pageCount: Int,
    val title: String?,
    val author: String?,
    val subject: String?,
    val creator: String?,
    val isEncrypted: Boolean,
    val canPrint: Boolean,
    val canExtractContent: Boolean,
    val canModify: Boolean,
    val fileSizeBytes: Long
)

/**
 * Full local PDF conversion engine combining Android native PdfRenderer / PdfDocument
 * with PDFBox-Android for manipulation, compression, encryption, watermarks, and text extraction.
 */
class PdfConversionEngine(
    private val context: Context,
    private val fileInspector: SafFileInspector,
    private val tempFileManager: TempFileManager,
    private val outputSaver: OutputSaver
) : ConversionEngine {

    override val engineId: String = "android_pdf_engine"

    init {
        runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
    }

    private val imageFormats = setOf(FileFormat.JPG, FileFormat.PNG, FileFormat.WEBP)
    private val textToPdfFormats = setOf(FileFormat.TXT, FileFormat.MARKDOWN, FileFormat.HTML)

    override fun supports(sourceFormat: FileFormat, targetFormat: FileFormat): Boolean = when {
        sourceFormat == FileFormat.PDF && targetFormat in imageFormats -> true
        sourceFormat == FileFormat.PDF && targetFormat == FileFormat.TXT -> true
        sourceFormat in imageFormats && targetFormat == FileFormat.PDF -> true
        sourceFormat in textToPdfFormats && targetFormat == FileFormat.PDF -> true
        else -> false
    }

    override suspend fun convert(
        request: ConversionRequest,
        onProgress: (ConversionProgress) -> Unit
    ): ConversionResult {
        val startMs = System.currentTimeMillis()
        val jobDir = tempFileManager.createJobDir(request.jobId)
        return try {
            val outputs = when {
                request.sourceFormat == FileFormat.PDF && request.targetFormat in imageFormats ->
                    pdfToImages(request, jobDir, onProgress)
                request.sourceFormat == FileFormat.PDF && request.targetFormat == FileFormat.TXT ->
                    listOf(pdfToText(request, jobDir))
                request.sourceFormat in imageFormats && request.targetFormat == FileFormat.PDF ->
                    listOf(imagesToPdf(request, jobDir, onProgress))
                request.sourceFormat in textToPdfFormats && request.targetFormat == FileFormat.PDF ->
                    listOf(textToPdf(request, jobDir))
                else -> throw AppException(ErrorCode.UNSUPPORTED_FORMAT)
            }
            ConversionResult.Success(
                jobId = request.jobId,
                outputs = outputs,
                durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            )
        } catch (ipe: InvalidPasswordException) {
            ConversionResult.Failure(
                request.jobId,
                AppError(ErrorCode.INVALID_PASSWORD),
                (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            )
        } catch (ae: AppException) {
            ConversionResult.Failure(
                request.jobId,
                ae.error,
                (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            )
        } catch (oom: OutOfMemoryError) {
            System.gc()
            ConversionResult.Failure(
                request.jobId,
                AppError(ErrorCode.OUT_OF_MEMORY),
                (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            )
        }
    }

    private suspend fun pdfToImages(
        request: ConversionRequest,
        jobDir: File,
        onProgress: (ConversionProgress) -> Unit
    ): List<OutputArtifact> {
        val pdfFile = fileInspector.copyUriToTempFile(request.sourceUris.first(), File(jobDir, "input.pdf"))
        val renderTarget = prepareReadablePdfForRenderer(pdfFile, jobDir, request.options.password)
        val pfd = ParcelFileDescriptor.open(renderTarget, ParcelFileDescriptor.MODE_READ_ONLY)
        val outputs = mutableListOf<OutputArtifact>()
        try {
            pfd.use { fd ->
                val renderer = try {
                    PdfRenderer(fd)
                } catch (se: SecurityException) {
                    throw AppException(ErrorCode.PASSWORD_REQUIRED, cause = se)
                }
                renderer.use { pdf ->
                    if (pdf.pageCount <= 0) throw AppException(ErrorCode.INVALID_FILE, "PDF has no pages.")
                    val selectedPages = try {
                        Formatters.parsePageSelection(request.options.pageRangeSpec, pdf.pageCount)
                    } catch (e: IllegalArgumentException) {
                        throw AppException(ErrorCode.INVALID_PARAMETERS, e.message ?: "Invalid page range.")
                    }
                    val dpiScale = (request.options.dpi.coerceIn(72, 300) / 72f)
                    selectedPages.forEachIndexed { idx, pageIndex ->
                        coroutineContext.ensureActive()
                        onProgress(
                            ConversionProgress(
                                request.jobId,
                                idx.toFloat() / selectedPages.size.toFloat(),
                                idx + 1,
                                selectedPages.size,
                                "Rendering page ${pageIndex + 1} (${idx + 1}/${selectedPages.size})"
                            )
                        )
                        pdf.openPage(pageIndex).use { page ->
                            // Clamp maximum dimension to avoid OOM on low-memory devices
                            val rawW = (page.width * dpiScale).roundToInt().coerceAtLeast(1)
                            val rawH = (page.height * dpiScale).roundToInt().coerceAtLeast(1)
                            val maxSide = maxOf(rawW, rawH)
                            val clamp = if (maxSide > 3200) 3200f / maxSide else 1f
                            val w = (rawW * clamp).roundToInt().coerceAtLeast(1)
                            val h = (rawH * clamp).roundToInt().coerceAtLeast(1)

                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            try {
                                Canvas(bmp).drawColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val tempImg = File(jobDir, "page_${pageIndex + 1}.${request.targetFormat.extension}")
                                FileOutputStream(tempImg).use { out ->
                                    bmp.compress(
                                        compressFormatFor(request.targetFormat, request.options.quality),
                                        request.options.quality.coerceIn(1, 100),
                                        out
                                    )
                                }
                                val name = FilenameSanitizer.buildOutputFileName(
                                    "${request.outputBaseName}_p${pageIndex + 1}",
                                    request.targetFormat.extension
                                )
                                outputs.add(
                                    outputSaver.saveFile(tempImg, name, request.targetFormat.mimeType, request.destinationTreeUri)
                                )
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                }
            }
        } finally {
            if (renderTarget !== pdfFile) runCatching { renderTarget.delete() }
        }
        return outputs
    }

    private suspend fun imagesToPdf(
        request: ConversionRequest,
        jobDir: File,
        onProgress: (ConversionProgress) -> Unit
    ): OutputArtifact {
        val pdfDoc = PdfDocument()
        try {
            request.sourceUris.forEachIndexed { idx, uri ->
                coroutineContext.ensureActive()
                onProgress(
                    ConversionProgress(
                        request.jobId,
                        idx.toFloat() / request.sourceUris.size.toFloat(),
                        idx + 1,
                        request.sourceUris.size,
                        "Adding image ${idx + 1}/${request.sourceUris.size}"
                    )
                )
                val imgFile = fileInspector.copyUriToTempFile(uri, File(jobDir, "img_$idx"))
                val bmp = decodeForPdf(imgFile, 2400)
                    ?: throw AppException(ErrorCode.INVALID_FILE, "Could not read image #${idx + 1}.")
                try {
                    val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, idx + 1).create()
                    val page = pdfDoc.startPage(pageInfo)
                    page.canvas.drawColor(Color.WHITE)
                    page.canvas.drawBitmap(bmp, 0f, 0f, null)
                    pdfDoc.finishPage(page)
                } finally {
                    bmp.recycle()
                }
            }
            val outFile = File(jobDir, "combined.pdf")
            FileOutputStream(outFile).use { pdfDoc.writeTo(it) }
            return outputSaver.saveFile(
                outFile,
                FilenameSanitizer.buildOutputFileName(request.outputBaseName, "pdf"),
                FileFormat.PDF.mimeType,
                request.destinationTreeUri
            )
        } finally {
            pdfDoc.close()
        }
    }

    private suspend fun textToPdf(request: ConversionRequest, jobDir: File): OutputArtifact {
        val rawText = fileInspector.openInputStream(request.sourceUris.first()).bufferedReader(Charsets.UTF_8).use {
            it.readText()
        }
        val cleanText = when (request.sourceFormat) {
            FileFormat.HTML -> TextTransformer.htmlToTxt(rawText)
            FileFormat.MARKDOWN -> TextTransformer.markdownToTxt(rawText)
            else -> rawText
        }
        val tempPdf = renderPlainTextToPdf(cleanText, File(jobDir, "text.pdf"))
        return outputSaver.saveFile(
            tempPdf,
            FilenameSanitizer.buildOutputFileName(request.outputBaseName, "pdf"),
            FileFormat.PDF.mimeType,
            request.destinationTreeUri
        )
    }

    fun renderPlainTextToPdf(text: String, outputFile: File): File {
        val pageWidth = 595 // A4 at 72 pt/in
        val pageHeight = 842
        val margin = 48
        val contentWidth = pageWidth - margin * 2
        val usableHeight = pageHeight - margin * 2

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 11.5f
        }
        val layout = StaticLayout.Builder
            .obtain(text.ifEmpty { " " }, 0, text.ifEmpty { " " }.length, textPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.15f)
            .build()

        val pdfDoc = PdfDocument()
        try {
            var lineIndex = 0
            var pageNumber = 1
            while (lineIndex < layout.lineCount) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber++).create()
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                canvas.save()
                canvas.translate(margin.toFloat(), margin.toFloat())

                val startY = layout.getLineTop(lineIndex)
                var endLine = lineIndex
                while (endLine < layout.lineCount &&
                    layout.getLineBottom(endLine) - startY <= usableHeight
                ) {
                    endLine++
                }
                if (endLine == lineIndex) endLine++ // Always advance at least 1 line
                val clipBottom = (layout.getLineBottom(endLine - 1) - startY).toFloat()
                canvas.clipRect(0f, 0f, contentWidth.toFloat(), clipBottom)
                canvas.translate(0f, -startY.toFloat())
                layout.draw(canvas)
                canvas.restore()
                pdfDoc.finishPage(page)
                lineIndex = endLine
            }
            FileOutputStream(outputFile).use { pdfDoc.writeTo(it) }
        } finally {
            pdfDoc.close()
        }
        return outputFile
    }

    private suspend fun pdfToText(request: ConversionRequest, jobDir: File): OutputArtifact {
        val pdfFile = fileInspector.copyUriToTempFile(request.sourceUris.first(), File(jobDir, "in.pdf"))
        val extracted = extractText(pdfFile, request.options.password)
        val outTxt = File(jobDir, "extracted.txt")
        outTxt.writeText(extracted, Charsets.UTF_8)
        return outputSaver.saveFile(
            outTxt,
            FilenameSanitizer.buildOutputFileName(request.outputBaseName, "txt"),
            FileFormat.TXT.mimeType,
            request.destinationTreeUri
        )
    }

    // ---- PDF Toolkit Operations (PDFBox-Android) ----

    suspend fun inspectMetadata(pdfFile: File, password: String? = null): PdfMetadataInfo =
        withContext(Dispatchers.IO) {
            loadPdf(pdfFile, password).use { doc ->
                val info = doc.documentInformation
                val perms = doc.currentAccessPermission
                PdfMetadataInfo(
                    pageCount = doc.numberOfPages,
                    title = info.title,
                    author = info.author,
                    subject = info.subject,
                    creator = info.creator,
                    isEncrypted = doc.isEncrypted,
                    canPrint = perms.canPrint(),
                    canExtractContent = perms.canExtractContent(),
                    canModify = perms.canModify(),
                    fileSizeBytes = pdfFile.length()
                )
            }
        }

    suspend fun extractText(pdfFile: File, password: String? = null): String =
        withContext(Dispatchers.IO) {
            loadPdf(pdfFile, password).use { doc ->
                PDFTextStripper().getText(doc)
            }
        }

    suspend fun mergePdfs(inputFiles: List<File>, outputFile: File): File =
        withContext(Dispatchers.IO) {
            if (inputFiles.size < 2) {
                throw AppException(ErrorCode.INVALID_PARAMETERS, "Select at least two PDF files to merge.")
            }
            val merger = PDFMergerUtility().apply {
                destinationFileName = outputFile.absolutePath
                inputFiles.forEach { addSource(it) }
            }
            merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
            outputFile
        }

    suspend fun splitPdf(
        inputFile: File,
        pageRangeSpec: String,
        outputFile: File,
        password: String? = null
    ): File = withContext(Dispatchers.IO) {
        loadPdf(inputFile, password).use { src ->
            val indices = Formatters.parsePageSelection(pageRangeSpec, src.numberOfPages)
            PDDocument().use { dst ->
                for (idx in indices) dst.addPage(src.getPage(idx))
                dst.save(outputFile)
            }
        }
        outputFile
    }

    suspend fun splitEveryPage(
        inputFile: File,
        outputDir: File,
        baseName: String,
        password: String? = null
    ): List<File> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val files = mutableListOf<File>()
        loadPdf(inputFile, password).use { src ->
            for (idx in 0 until src.numberOfPages) {
                PDDocument().use { single ->
                    single.addPage(src.getPage(idx))
                    val out = File(outputDir, "${FilenameSanitizer.sanitizeBaseName(baseName)}_page_${idx + 1}.pdf")
                    single.save(out)
                    files.add(out)
                }
            }
        }
        files
    }

    suspend fun organizePdf(
        inputFile: File,
        outputFile: File,
        pageOrderZeroBased: List<Int>,
        rotationsByIndex: Map<Int, Int> = emptyMap(),
        insertBlankAfterIndices: Set<Int> = emptySet(),
        password: String? = null
    ): File = withContext(Dispatchers.IO) {
        loadPdf(inputFile, password).use { src ->
            PDDocument().use { dst ->
                for (idx in pageOrderZeroBased) {
                    if (idx !in 0 until src.numberOfPages) continue
                    // importPage clones the page dictionary so duplicate indices (e.g. [0, 0]) never alias
                    val pageCopy = dst.importPage(src.getPage(idx))
                    val deltaRot = rotationsByIndex[idx] ?: 0
                    if (deltaRot != 0) pageCopy.rotation = (pageCopy.rotation + deltaRot).mod(360)
                    if (idx in insertBlankAfterIndices) {
                        dst.addPage(PDPage(pageCopy.mediaBox ?: PDRectangle.A4))
                    }
                }
                if (dst.numberOfPages == 0) {
                    throw AppException(ErrorCode.INVALID_PARAMETERS, "Cannot save a PDF with zero pages.")
                }
                dst.save(outputFile)
            }
        }
        outputFile
    }

    suspend fun addWatermarkAndPageNumbers(
        inputFile: File,
        outputFile: File,
        watermarkText: String?,
        addPageNumbers: Boolean,
        password: String? = null
    ): File = withContext(Dispatchers.IO) {
        loadPdf(inputFile, password).use { doc ->
            val total = doc.numberOfPages
            val font = PDType1Font.HELVETICA_BOLD
            val cleanWatermark = watermarkText?.trim()?.take(64).orEmpty()
            val needsUnicodeBitmap = cleanWatermark.isNotEmpty() && !isWinAnsiEncodable(cleanWatermark)
            val unicodeBmp = if (needsUnicodeBitmap) renderWatermarkBitmap(cleanWatermark) else null
            try {
                val unicodePdImg = unicodeBmp?.let { LosslessFactory.createFromImage(doc, it) }
                for (i in 0 until total) {
                    val page = doc.getPage(i)
                    val box = page.mediaBox
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        if (cleanWatermark.isNotEmpty()) {
                            if (unicodePdImg != null && unicodeBmp != null) {
                                // Draw shaped Unicode/Hindi/emoji watermark via transparent bitmap (fixes BUG-003)
                                val targetW = (box.width * 0.65f).coerceAtMost(unicodeBmp.width.toFloat())
                                val aspect = unicodeBmp.height.toFloat() / unicodeBmp.width.toFloat().coerceAtLeast(1f)
                                val targetH = targetW * aspect
                                cs.saveGraphicsState()
                                cs.transform(
                                    Matrix.getRotateInstance(Math.toRadians(30.0), box.width * 0.22f, box.height * 0.38f)
                                )
                                cs.drawImage(unicodePdImg, 0f, 0f, targetW, targetH)
                                cs.restoreGraphicsState()
                            } else {
                                cs.beginText()
                                cs.setFont(font, 36f)
                                cs.setNonStrokingColor(180, 180, 180)
                                cs.setTextMatrix(
                                    Matrix.getRotateInstance(Math.toRadians(35.0), box.width * 0.2f, box.height * 0.35f)
                                )
                                cs.showText(cleanWatermark)
                                cs.endText()
                            }
                        }
                        if (addPageNumbers) {
                            val label = "Page ${i + 1} of $total"
                            cs.beginText()
                            cs.setFont(PDType1Font.HELVETICA, 10f)
                            cs.setNonStrokingColor(90, 90, 90)
                            cs.newLineAtOffset(box.width * 0.5f - 28f, 20f)
                            cs.showText(label)
                            cs.endText()
                        }
                    }
                }
                doc.save(outputFile)
            } finally {
                unicodeBmp?.recycle()
            }
        }
        outputFile
    }

    private fun isWinAnsiEncodable(text: String): Boolean = text.all { ch ->
        ch.code in 0x20..0x7E && runCatching { WinAnsiEncoding.INSTANCE.contains(ch.code) }.getOrDefault(false)
    }

    private fun renderWatermarkBitmap(text: String): Bitmap {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 110, 110, 110)
            textSize = 72f
            isFakeBoldText = true
        }
        val maxWidth = 1000
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        val w = layout.width.coerceAtLeast(1)
        val h = layout.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        layout.draw(canvas)
        return bmp
    }

    suspend fun encryptPdf(
        inputFile: File,
        outputFile: File,
        userPassword: String,
        ownerPassword: String = userPassword
    ): File = withContext(Dispatchers.IO) {
        if (userPassword.isEmpty()) {
            throw AppException(ErrorCode.INVALID_PARAMETERS, "Password cannot be empty.")
        }
        loadPdf(inputFile, null).use { doc ->
            val ap = AccessPermission().apply { setCanModify(false) }
            val policy = StandardProtectionPolicy(ownerPassword, userPassword, ap).apply {
                encryptionKeyLength = 128
            }
            doc.protect(policy)
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun unlockPdf(
        inputFile: File,
        outputFile: File,
        validPassword: String
    ): File = withContext(Dispatchers.IO) {
        loadPdf(inputFile, validPassword).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            doc.save(outputFile)
        }
        outputFile
    }

    /**
     * Decrypts a password-protected PDF into a temporary file so Android's native PdfRenderer
     * (which lacks password APIs prior to API 35) can render pages cleanly.
     */
    fun prepareReadablePdfForRenderer(inputFile: File, tempDir: File, password: String?): File {
        if (password.isNullOrEmpty()) return inputFile
        val decrypted = File(tempDir, "unlocked_${System.nanoTime()}.pdf")
        loadPdf(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            doc.save(decrypted)
        }
        return decrypted
    }

    /**
     * Re-renders pages as compressed JPEGs inside a new PDF.
     * Transparently reports actual resulting size (never claims fake savings).
     */
    suspend fun compressPdf(
        inputFile: File,
        outputFile: File,
        level: CompressionLevel,
        password: String? = null
    ): Pair<Long, Long> = withContext(Dispatchers.IO) {
        val originalSize = inputFile.length()
        val tempDir = outputFile.parentFile ?: inputFile.parentFile ?: context.cacheDir
        val renderTarget = prepareReadablePdfForRenderer(inputFile, tempDir, password)
        try {
            val pfd = ParcelFileDescriptor.open(renderTarget, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd.use { fd ->
                val renderer = try {
                    PdfRenderer(fd)
                } catch (se: SecurityException) {
                    throw AppException(ErrorCode.PASSWORD_REQUIRED, cause = se)
                }
                renderer.use { pdf ->
                    PDDocument().use { outDoc ->
                        for (i in 0 until pdf.pageCount) {
                            pdf.openPage(i).use { page ->
                                val scale = min(1f, level.maxEdgePx.toFloat() / maxOf(page.width, page.height).toFloat())
                                    .coerceAtLeast(0.5f)
                                val rawW = (page.width * scale * 1.5f).roundToInt().coerceAtLeast(1)
                                val rawH = (page.height * scale * 1.5f).roundToInt().coerceAtLeast(1)
                                val maxEdge = maxOf(rawW, rawH)
                                val clamp = if (maxEdge > 2200) 2200f / maxEdge else 1f
                                val w = (rawW * clamp).roundToInt().coerceAtLeast(1)
                                val h = (rawH * clamp).roundToInt().coerceAtLeast(1)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                try {
                                    Canvas(bmp).drawColor(Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    val pdPage = PDPage(PDRectangle(page.width.toFloat(), page.height.toFloat()))
                                    outDoc.addPage(pdPage)
                                    val pdImg = JPEGFactory.createFromImage(outDoc, bmp, level.jpegQuality / 100f)
                                    PDPageContentStream(outDoc, pdPage).use { cs ->
                                        cs.drawImage(pdImg, 0f, 0f, page.width.toFloat(), page.height.toFloat())
                                    }
                                } finally {
                                    bmp.recycle()
                                }
                            }
                        }
                        if (outDoc.numberOfPages == 0) {
                            throw AppException(ErrorCode.INVALID_FILE, "PDF has no readable pages to compress.")
                        }
                        outDoc.save(outputFile)
                    }
                }
            }
            if (!outputFile.exists() || outputFile.length() <= 0L) {
                throw AppException(ErrorCode.OUTPUT_VALIDATION_FAILED, "Compressed PDF could not be written.")
            }
        } finally {
            if (renderTarget !== inputFile) runCatching { renderTarget.delete() }
        }
        originalSize to outputFile.length()
    }

    private fun loadPdf(file: File, password: String?): PDDocument = try {
        if (password.isNullOrEmpty()) {
            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly())
        } else {
            PDDocument.load(file, password, MemoryUsageSetting.setupTempFileOnly())
        }
    } catch (ipe: InvalidPasswordException) {
        if (password.isNullOrEmpty()) {
            throw AppException(ErrorCode.PASSWORD_REQUIRED, cause = ipe)
        } else {
            throw AppException(ErrorCode.INVALID_PASSWORD, cause = ipe)
        }
    }

    private fun decodeForPdf(file: File, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxEdge) sample *= 2
        return BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }

    @Suppress("DEPRECATION")
    private fun compressFormatFor(target: FileFormat, quality: Int): Bitmap.CompressFormat = when (target) {
        FileFormat.JPG -> Bitmap.CompressFormat.JPEG
        FileFormat.PNG -> Bitmap.CompressFormat.PNG
        FileFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (quality >= 100) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        else -> Bitmap.CompressFormat.JPEG
    }
}
