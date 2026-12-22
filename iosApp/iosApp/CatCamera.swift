import AVFoundation
import ComposeApp
import CoreImage
import CoreLocation
import UIKit
import Vision

/// Back camera + Vision animal detector + depth for the campus cat catch screen.
/// Kotlin draws the game on top; this view only shows the camera and reports where a cat is,
/// how far it is and whether it looks like a picture (a cat on a screen or a printed photo).
final class CatCameraProvider: NSObject, NativeCatCamera, CLLocationManagerDelegate {
    private let locationManager = CLLocationManager()
    private var location: CLLocation?
    private var isActive = false

    func start(listener: NativeCatCameraListener) -> UIView {
        isActive = true
        let view = CatCameraUIView(listener: listener)
        view.begin()
        // Where a cat was seen puts it on the campus map; the camera works without it.
        locationManager.delegate = self
        locationManager.desiredAccuracy = kCLLocationAccuracyNearestTenMeters
        locationManager.requestWhenInUseAuthorization()
        let auth = locationManager.authorizationStatus
        if auth == .authorizedWhenInUse || auth == .authorizedAlways {
            locationManager.startUpdatingLocation()
        }
        return view
    }

    func stop(view: UIView) {
        isActive = false
        location = nil
        (view as? CatCameraUIView)?.end()
        locationManager.stopUpdatingLocation()
    }

    /// The latest fix, or the phone's last known one (a few minutes old at most) when the first
    /// update has not come yet: a cat caught right after opening the camera still gets its place.
    private var place: CLLocation? {
        guard isActive else { return nil }
        if let location { return location }
        guard let cached = locationManager.location, cached.horizontalAccuracy >= 0,
              -cached.timestamp.timeIntervalSinceNow < 300 else { return nil }
        return cached
    }

    func latitude() -> Double { place?.coordinate.latitude ?? .nan }

    func longitude() -> Double { place?.coordinate.longitude ?? .nan }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard isActive else { return }
        if let last = locations.last, last.horizontalAccuracy >= 0 { location = last }
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        guard isActive else { return }
        if manager.authorizationStatus == .authorizedWhenInUse || manager.authorizationStatus == .authorizedAlways {
            manager.startUpdatingLocation()
        }
    }

    func captureCatPhotoPng(view: UIView, callback: NativeCatPhotoCallback) {
        guard let cameraView = view as? CatCameraUIView else {
            DispatchQueue.main.async { callback.onPhoto(data: nil) }
            return
        }
        cameraView.captureCatPhotoPng { data in
            callback.onPhoto(data: data)
        }
    }

    func hasTorch(view: UIView) -> Bool {
        (view as? CatCameraUIView)?.hasTorch ?? false
    }

    func setTorch(view: UIView, on: Bool) {
        (view as? CatCameraUIView)?.setTorch(on)
    }
}

private final class CatCameraUIView: UIView, AVCaptureDataOutputSynchronizerDelegate, AVCaptureVideoDataOutputSampleBufferDelegate {
    override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
    private var previewLayer: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }

    private let listener: NativeCatCameraListener
    private let session = AVCaptureSession()
    private let sessionQueue = DispatchQueue(label: "good4.catcamera.session")
    private let visionQueue = DispatchQueue(label: "good4.catcamera.vision")
    /// Lifting the cat out and encoding the photo can take seconds; it must not hold up the frames.
    private let photoQueue = DispatchQueue(label: "good4.catcamera.photo", qos: .userInitiated)
    private let ciContext = CIContext()
    private let videoOutput = AVCaptureVideoDataOutput()
    private let depthOutput = AVCaptureDepthDataOutput()
    private var synchronizer: AVCaptureDataOutputSynchronizer?

    // Touched only on visionQueue.
    private var lastAnalysis = Date.distantPast
    private var lastCatSeen = Date.distantPast
    private var lastImage: CIImage?
    private var lastBox: CGRect?
    private var smoothed: CGRect?
    private var smoothedMeters: Double?
    private var screenHistory: [Bool] = []
    private var lastScreenCheck = Date.distantPast
    private var lastScreenScore = -1.0
    private var portraitFov: Double = 42

    // Touched only on sessionQueue.
    private var captureDevice: AVCaptureDevice?
    private var isEnded = false

    // Touched only on the main thread.
    private var torchSupported = false
    private var mainEnded = false

    /// The back light, for catching cats in the dark.
    var hasTorch: Bool { torchSupported }

    func setTorch(_ on: Bool) {
        sessionQueue.async { [weak self] in
            guard let self, !self.isEnded, let device = self.captureDevice, device.hasTorch, (try? device.lockForConfiguration()) != nil else { return }
            if on, device.isTorchModeSupported(.on) { try? device.setTorchModeOn(level: 0.8) } else { device.torchMode = .off }
            device.unlockForConfiguration()
        }
    }

    init(listener: NativeCatCameraListener) {
        self.listener = listener
        super.init(frame: .zero)
        backgroundColor = .black
        previewLayer.videoGravity = .resizeAspectFill
        previewLayer.session = session
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) is not used") }

    func begin() {
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            configureAndRun()
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { [weak self] granted in
                if granted { self?.configureAndRun() } else { self?.reportUnavailable() }
            }
        default:
            reportUnavailable()
        }
    }

    func end() {
        DispatchQueue.main.async { [weak self] in
            self?.mainEnded = true
            self?.torchSupported = false
            self?.previewLayer.session = nil
        }
        sessionQueue.async { [weak self] in
            guard let self else { return }
            self.isEnded = true
            self.synchronizer?.setDelegate(nil, queue: nil)
            self.synchronizer = nil
            self.videoOutput.setSampleBufferDelegate(nil, queue: nil)
            if self.session.isRunning { self.session.stopRunning() }
            self.captureDevice = nil
        }
        visionQueue.async { [weak self] in
            self?.lastImage = nil
            self?.lastBox = nil
        }
    }

    private func reportUnavailable() {
        DispatchQueue.main.async { [weak self] in
            guard let self, !self.mainEnded else { return }
            self.listener.onUnavailable()
        }
    }

    /// A back camera that can measure depth (LiDAR on Pro models, two lenses on the others).
    private func depthCamera() -> AVCaptureDevice? {
        var types: [AVCaptureDevice.DeviceType] = []
        if #available(iOS 15.4, *) { types.append(.builtInLiDARDepthCamera) }
        types += [.builtInDualWideCamera, .builtInDualCamera, .builtInTripleCamera]
        return AVCaptureDevice.DiscoverySession(deviceTypes: types, mediaType: .video, position: .back)
            .devices
            .first { device in device.formats.contains { !$0.supportedDepthDataFormats.isEmpty } }
    }

    private func configureAndRun() {
        sessionQueue.async { [weak self] in
            guard let self, !self.isEnded else { return }
            let depthDevice = self.depthCamera()
            guard let device = depthDevice ?? AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
                  let input = try? AVCaptureDeviceInput(device: device),
                  self.session.canAddInput(input) else {
                self.reportUnavailable()
                return
            }
            self.captureDevice = device
            let hasTorch = device.hasTorch
            DispatchQueue.main.async { [weak self] in
                guard let self, !self.mainEnded else { return }
                self.torchSupported = hasTorch
            }
            self.session.beginConfiguration()
            self.session.addInput(input)

            self.videoOutput.alwaysDiscardsLateVideoFrames = true
            self.videoOutput.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA]
            if self.session.canAddOutput(self.videoOutput) { self.session.addOutput(self.videoOutput) }

            var usesDepth = false
            if depthDevice != nil, self.session.canAddOutput(self.depthOutput) {
                self.session.addOutput(self.depthOutput)
                self.depthOutput.isFilteringEnabled = true
                self.depthOutput.alwaysDiscardsLateDepthData = true
                usesDepth = self.selectDepthFormat(device)
                if !usesDepth {
                    self.session.removeOutput(self.depthOutput)
                }
            }
            if !usesDepth, self.session.canSetSessionPreset(.hd1920x1080) {
                self.session.sessionPreset = .hd1920x1080
            }
            self.session.commitConfiguration()

            // Virtual two-lens cameras start on the ultra wide lens; move to the main lens like the Camera app.
            var zoom: CGFloat = 1
            if let switchOver = device.virtualDeviceSwitchOverVideoZoomFactors.first, (try? device.lockForConfiguration()) != nil {
                let targetZoom = CGFloat(truncating: switchOver)
                zoom = min(max(targetZoom, device.minAvailableVideoZoomFactor), device.activeFormat.videoMaxZoomFactor)
                device.videoZoomFactor = zoom
                device.unlockForConfiguration()
            }

            // The format's field of view runs along its long side; portrait width is the short side.
            let dims = CMVideoFormatDescriptionGetDimensions(device.activeFormat.formatDescription)
            let longFov = Double(device.activeFormat.videoFieldOfView) * .pi / 180
            let ratio = Double(min(dims.width, dims.height)) / Double(max(dims.width, dims.height))
            let shortFov = 2 * atan(tan(longFov / 2) * ratio / Double(zoom)) * 180 / .pi

            if usesDepth {
                let sync = AVCaptureDataOutputSynchronizer(dataOutputs: [self.videoOutput, self.depthOutput])
                sync.setDelegate(self, queue: self.visionQueue)
                self.synchronizer = sync
            } else {
                self.videoOutput.setSampleBufferDelegate(self, queue: self.visionQueue)
            }
            self.visionQueue.async { [weak self] in self?.portraitFov = shortFov }
            guard !self.isEnded else { return }
            self.session.startRunning()
        }
    }

    /// Picks a ~1080p video format that also delivers depth, and the largest float depth map for it.
    private func selectDepthFormat(_ device: AVCaptureDevice) -> Bool {
        let candidates = device.formats.filter { format in
            let d = CMVideoFormatDescriptionGetDimensions(format.formatDescription)
            return !format.supportedDepthDataFormats.isEmpty && d.width <= 1920 && d.width >= 1280
        }
        guard let format = candidates.max(by: {
            CMVideoFormatDescriptionGetDimensions($0.formatDescription).width < CMVideoFormatDescriptionGetDimensions($1.formatDescription).width
        }) else { return false }
        let depthFormat = format.supportedDepthDataFormats
            .filter {
                let type = CMFormatDescriptionGetMediaSubType($0.formatDescription)
                return type == kCVPixelFormatType_DepthFloat32 || type == kCVPixelFormatType_DisparityFloat32
            }
            .max { CMVideoFormatDescriptionGetDimensions($0.formatDescription).width < CMVideoFormatDescriptionGetDimensions($1.formatDescription).width }
        guard let depthFormat, (try? device.lockForConfiguration()) != nil else { return false }
        session.sessionPreset = .inputPriority
        device.activeFormat = format
        device.activeDepthDataFormat = depthFormat
        device.unlockForConfiguration()
        return true
    }

    // MARK: Frames

    func dataOutputSynchronizer(_ synchronizer: AVCaptureDataOutputSynchronizer, didOutput collection: AVCaptureSynchronizedDataCollection) {
        guard let video = collection.synchronizedData(for: videoOutput) as? AVCaptureSynchronizedSampleBufferData,
              !video.sampleBufferWasDropped,
              let pixelBuffer = CMSampleBufferGetImageBuffer(video.sampleBuffer) else { return }
        var depthMap: CVPixelBuffer?
        if let depth = collection.synchronizedData(for: depthOutput) as? AVCaptureSynchronizedDepthData, !depth.depthDataWasDropped {
            depthMap = depth.depthData.converting(toDepthDataType: kCVPixelFormatType_DepthFloat32).depthDataMap
        }
        analyze(pixelBuffer, depthMap)
    }

    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer, from connection: AVCaptureConnection) {
        guard let pixelBuffer = CMSampleBufferGetImageBuffer(sampleBuffer) else { return }
        analyze(pixelBuffer, nil)
    }

    /// Frames arrive in the sensor's landscape orientation; `.right` makes them upright portrait.
    private func analyze(_ pixelBuffer: CVPixelBuffer, _ depthMap: CVPixelBuffer?) {
        let now = Date()
        guard now.timeIntervalSince(lastAnalysis) > 0.1 else { return }
        lastAnalysis = now

        let request = VNRecognizeAnimalsRequest()
        let handler = VNImageRequestHandler(cvPixelBuffer: pixelBuffer, orientation: .right)
        try? handler.perform([request])

        let cats = (request.results ?? []).filter { observation in
            observation.labels.contains { $0.identifier == VNAnimalIdentifier.cat.rawValue && $0.confidence > 0.4 }
        }
        // Upright size is the sensor size turned on its side.
        let imageWidth = CGFloat(CVPixelBufferGetHeight(pixelBuffer))
        let imageHeight = CGFloat(CVPixelBufferGetWidth(pixelBuffer))

        guard let cat = cats.max(by: { $0.boundingBox.width * $0.boundingBox.height < $1.boundingBox.width * $1.boundingBox.height }) else {
            // Keep the last box briefly so one missed frame doesn't make the ring blink.
            if now.timeIntervalSince(lastCatSeen) > 0.7, smoothed != nil {
                smoothed = nil
                lastBox = nil
                lastImage = nil
                smoothedMeters = nil
                screenHistory.removeAll()
                lastScreenScore = -1
                DispatchQueue.main.async { [weak self] in
                    guard let self, !self.mainEnded else { return }
                    self.listener.onNoCat()
                }
            }
            return
        }
        lastCatSeen = now

        // Vision boxes are normalised with the origin at the bottom left; flip to top-left.
        let raw = cat.boundingBox
        let box = CGRect(x: raw.minX, y: 1 - raw.maxY, width: raw.width, height: raw.height)
        let blended = smoothed.map { previous in
            let k: CGFloat = 0.45
            return CGRect(
                x: previous.minX + (box.minX - previous.minX) * k,
                y: previous.minY + (box.minY - previous.minY) * k,
                width: previous.width + (box.width - previous.width) * k,
                height: previous.height + (box.height - previous.height) * k
            )
        } ?? box
        smoothed = blended
        lastBox = box
        lastImage = CIImage(cvPixelBuffer: pixelBuffer).oriented(.right)

        var meters = -1.0
        if let depthMap, let reading = DepthReading(depthMap), let m = reading.medianMeters(in: box) {
            smoothedMeters = smoothedMeters.map { $0 + (m - $0) * 0.35 } ?? m
            meters = smoothedMeters ?? m
        }

        // Is the cat on a screen or a printed photo? Ask Vision what the area around the cat shows.
        if now.timeIntervalSince(lastScreenCheck) > 0.35 {
            lastScreenCheck = now
            let score = screenScore(pixelBuffer, around: raw)
            lastScreenScore = score
            screenHistory.append(score > Self.screenThreshold)
            if screenHistory.count > 6 { screenHistory.removeFirst() }
        }
        // Err on the side of "picture": any of the last three checks seeing a screen is enough, and the
        // score is only reported (-1 means "still checking") once two checks have run.
        let looksLikeScreen = screenHistory.suffix(3).contains(true)
        let screenScoreNow = screenHistory.count >= 2 ? lastScreenScore : -1
        let fov = portraitFov

        DispatchQueue.main.async { [weak self] in
            guard let self, !self.mainEnded else { return }
            let viewSize = self.bounds.size
            guard viewSize.width > 0, viewSize.height > 0 else { return }
            // Same maths as resizeAspectFill: scale the image to cover the view, centred.
            let scale = max(viewSize.width / imageWidth, viewSize.height / imageHeight)
            let offsetX = (imageWidth * scale - viewSize.width) / 2
            let offsetY = (imageHeight * scale - viewSize.height) / 2
            let x = blended.minX * imageWidth * scale - offsetX
            let y = blended.minY * imageHeight * scale - offsetY
            let w = blended.width * imageWidth * scale
            let h = blended.height * imageHeight * scale
            self.listener.onCat(
                centerX: Double((x + w / 2) / viewSize.width),
                centerY: Double((y + h / 2) / viewSize.height),
                width: Double(w / viewSize.width),
                height: Double(h / viewSize.height),
                imageWidth: Double(blended.width),
                fovDeg: fov,
                depthMeters: meters,
                screenScore: screenScoreNow,
                looksLikeScreen: looksLikeScreen
            )
        }
    }

    /// Scene labels that mean "this cat is a picture": screens, phones, prints, paintings.
    private static let screenLabels: Set<String> = [
        "screenshot", "document", "computer", "computer_monitor", "laptop", "television",
        "phone", "printed_page", "painting", "frame", "consumer_electronics"
    ]
    private static let screenThreshold = 0.35

    /// The highest confidence among the screen-like labels for the area around the cat (the cat box
    /// grown by 60%), so a real cat sitting beside a laptop is not judged by the laptop.
    private func screenScore(_ pixelBuffer: CVPixelBuffer, around box: CGRect) -> Double {
        let request = VNClassifyImageRequest()
        request.regionOfInterest = box.insetBy(dx: -box.width * 0.3, dy: -box.height * 0.3)
            .intersection(CGRect(x: 0, y: 0, width: 1, height: 1))
        let handler = VNImageRequestHandler(cvPixelBuffer: pixelBuffer, orientation: .right)
        guard (try? handler.perform([request])) != nil else { return -1 }
        return Double((request.results ?? [])
            .filter { Self.screenLabels.contains($0.identifier) }
            .map(\.confidence)
            .max() ?? 0)
    }

    // MARK: Photo

    /// The last frame cropped around the cat, rendered off the main thread. On iOS 17+ the cat is
    /// lifted out of the background (transparent PNG, like a sticker); otherwise it is a square photo.
    func captureCatPhotoPng(onDone: @escaping (Data?) -> Void) {
        // Only the frame and box are read on the frames queue; the work itself runs on photoQueue,
        // so the camera can be closed (and the game shown) without waiting for it. The view is held
        // strongly until the photo is done: it is released as soon as the game opens.
        visionQueue.async {
            guard let image = self.lastImage, let box = self.lastBox else {
                DispatchQueue.main.async { onDone(nil) }
                return
            }
            self.photoQueue.async {
                self.renderCatPhoto(image: image, box: box, onDone: onDone)
            }
        }
    }

    private func renderCatPhoto(image: CIImage, box: CGRect, onDone: @escaping (Data?) -> Void) {
        let extent = image.extent
        // CIImage's origin is bottom left.
        let catRect = CGRect(
            x: extent.minX + box.minX * extent.width,
            y: extent.minY + (1 - box.maxY) * extent.height,
            width: box.width * extent.width,
            height: box.height * extent.height
        )
        let side = min(max(catRect.width, catRect.height) * 1.25, min(extent.width, extent.height))
        var crop = CGRect(x: catRect.midX - side / 2, y: catRect.midY - side / 2, width: side, height: side)
        crop.origin.x = min(max(crop.minX, extent.minX), extent.maxX - side)
        crop.origin.y = min(max(crop.minY, extent.minY), extent.maxY - side)
        let cropped = image.cropped(to: crop).transformed(by: CGAffineTransform(translationX: -crop.minX, y: -crop.minY))

        self.savePrototypeShots(frame: image, crop: cropped)

        var output = cropped
        if #available(iOS 17.0, *), let lifted = self.liftSubject(cropped) { output = lifted }
        output = Self.limitSide(output, to: Self.maxPhotoSide)
        let data: Data?
        if let cgImage = self.ciContext.createCGImage(output, from: output.extent) {
            data = UIImage(cgImage: cgImage).pngData()
        } else {
            data = nil
        }
        DispatchQueue.main.async { onDone(data) }
    }

    /// Longest side a saved cat photo may have. A close-up crop can be well over 1500 px; the
    /// album and profile never show it larger than this, and smaller files keep storage and
    /// (later) upload/download traffic down.
    static let maxPhotoSide: CGFloat = 768

    /// Scales the image down (never up) so its longest side is at most `maxSide`. The subject is
    /// lifted from the full-size crop first, so the mask edge stays sharp.
    static func limitSide(_ image: CIImage, to maxSide: CGFloat) -> CIImage {
        let extent = image.extent
        let longest = max(extent.width, extent.height)
        guard longest > maxSide, let filter = CIFilter(name: "CILanczosScaleTransform") else { return image }
        filter.setValue(image, forKey: kCIInputImageKey)
        filter.setValue(maxSide / longest, forKey: kCIInputScaleKey)
        filter.setValue(1.0, forKey: kCIInputAspectRatioKey)
        guard let scaled = filter.outputImage else { return image }
        // Lanczos can leave a fractional edge; keep only whole pixels, starting at the origin.
        let edge = scaled.extent
        let minX = edge.minX.rounded(.up), minY = edge.minY.rounded(.up)
        let rect = CGRect(x: minX, y: minY,
                          width: edge.maxX.rounded(.down) - minX,
                          height: edge.maxY.rounded(.down) - minY)
        return scaled.cropped(to: rect).transformed(by: CGAffineTransform(translationX: -rect.minX, y: -rect.minY))
    }

    /// Prototype only (debug builds): keeps every caught cat's frame and crop in the app's
    /// Documents/CampusCats folder, so campus shots can be pulled with devicectl for the
    /// photo-similarity test.
    private func savePrototypeShots(frame: CIImage, crop: CIImage) {
        #if DEBUG
        guard let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first else { return }
        let folder = docs.appendingPathComponent("CampusCats", isDirectory: true)
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyyMMdd-HHmmss"
        let stamp = formatter.string(from: Date())
        let space = CGColorSpace(name: CGColorSpace.sRGB)!
        try? ciContext.writeJPEGRepresentation(of: frame, to: folder.appendingPathComponent("\(stamp)-frame.jpg"), colorSpace: space)
        try? ciContext.writeJPEGRepresentation(of: crop, to: folder.appendingPathComponent("\(stamp)-crop.jpg"), colorSpace: space)
        #endif
    }

    @available(iOS 17.0, *)
    private func liftSubject(_ image: CIImage) -> CIImage? {
        let request = VNGenerateForegroundInstanceMaskRequest()
        let handler = VNImageRequestHandler(ciImage: image)
        guard (try? handler.perform([request])) != nil,
              let result = request.results?.first,
              let mask = try? result.generateScaledMaskForImage(forInstances: result.allInstances, from: handler) else { return nil }
        let maskImage = CIImage(cvPixelBuffer: mask)
        let filter = CIFilter(name: "CIBlendWithMask", parameters: [
            kCIInputImageKey: image,
            kCIInputBackgroundImageKey: CIImage.empty(),
            kCIInputMaskImageKey: maskImage
        ])
        return filter?.outputImage?.cropped(to: image.extent)
    }
}

/// Reads a float depth map that is in the sensor's landscape orientation, using upright portrait
/// coordinates (0..1, origin top left) like the Vision box.
private struct DepthReading {
    private let values: [Float]
    private let width: Int
    private let height: Int

    init?(_ map: CVPixelBuffer) {
        CVPixelBufferLockBaseAddress(map, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(map, .readOnly) }
        guard let base = CVPixelBufferGetBaseAddress(map) else { return nil }
        width = CVPixelBufferGetWidth(map)
        height = CVPixelBufferGetHeight(map)
        let rowBytes = CVPixelBufferGetBytesPerRow(map)
        var copy = [Float](repeating: 0, count: width * height)
        for row in 0..<height {
            let src = base.advanced(by: row * rowBytes).assumingMemoryBound(to: Float.self)
            for col in 0..<width { copy[row * width + col] = src[col] }
        }
        values = copy
    }

    /// Depth in metres at an upright point. Upright x runs against sensor y, upright y along sensor x.
    func meters(_ ux: CGFloat, _ uy: CGFloat) -> Double? {
        let sx = Int((uy * CGFloat(width - 1)).rounded())
        let sy = Int(((1 - ux) * CGFloat(height - 1)).rounded())
        guard sx >= 0, sx < width, sy >= 0, sy < height else { return nil }
        let v = values[sy * width + sx]
        return v.isFinite && v > 0.05 && v < 20 ? Double(v) : nil
    }

    /// Median depth over the middle of the cat's body.
    func medianMeters(in box: CGRect) -> Double? {
        var samples: [Double] = []
        for i in 0..<7 {
            for j in 0..<7 {
                let ux = box.minX + box.width * (0.25 + 0.5 * CGFloat(i) / 6)
                let uy = box.minY + box.height * (0.3 + 0.5 * CGFloat(j) / 6)
                if let m = meters(ux, uy) { samples.append(m) }
            }
        }
        guard samples.count >= 10 else { return nil }
        samples.sort()
        return samples[samples.count / 2]
    }

}
