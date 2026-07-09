# react-native-pos-printer

React Native native library module (Android only) for printing text, images, and PDF documents on POS Bluetooth thermal printers. It handles monochrome binarization, pixel-packing, page-by-page rendering, and Bluetooth socket connection control.

---

## Installation

Add this package to your React Native application's `dependencies` in `package.json` pointing directly to the GitHub repository:

```json
"dependencies": {
  "react-native-pos-printer": "github:Santoshkurmi/react-native-pos-printer"
}
```

Or install it directly via the terminal:

```bash
npm install github:Santoshkurmi/react-native-pos-printer
# or
yarn add github:Santoshkurmi/react-native-pos-printer
```

---

## Permissions Setup

Ensure the following permissions are declared inside the `AndroidManifest.xml` of your main React Native application (typically `android/app/src/main/AndroidManifest.xml`):

```xml
<!-- Required for Android 11 (API 30) and below -->
<uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />
<uses-permission android:name="android.permission.BLUETOOTH_ADMIN" android:maxSdkVersion="30" />

<!-- Required for Android 12 (API 31) and above -->
<uses-permission android:name="android.permission.BLUETOOTH_SCAN" android:usesPermissionFlags="neverForLocation" />
<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />

<!-- Required for Bluetooth scanning location queries -->
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
```

---

## Step-by-Step Usage

### 1. Request Runtime Permissions
On Android 12+ (API 31+), you **must** request Bluetooth permissions at runtime before initiating discovery or connections:

```typescript
import { PermissionsAndroid, Platform } from 'react-native';

async function requestBluetoothPermissions(): Promise<boolean> {
  if (Platform.OS !== 'android') return false;

  if (Platform.Version >= 31) {
    const grants = await PermissionsAndroid.requestMultiple([
      PermissionsAndroid.PERMISSIONS.BLUETOOTH_SCAN,
      PermissionsAndroid.PERMISSIONS.BLUETOOTH_CONNECT,
    ]);
    return (
      grants['android.permission.BLUETOOTH_SCAN'] === PermissionsAndroid.RESULTS.GRANTED &&
      grants['android.permission.BLUETOOTH_CONNECT'] === PermissionsAndroid.RESULTS.GRANTED
    );
  } else {
    const granted = await PermissionsAndroid.request(
      PermissionsAndroid.PERMISSIONS.ACCESS_FINE_LOCATION
    );
    return granted === PermissionsAndroid.RESULTS.GRANTED;
  }
}
```

### 2. Discover Nearby Printers
Subscribing to discovery events and starting the scan:

```typescript
import PosPrinter from 'react-native-pos-printer';

async function scanForPrinters() {
  const hasPermissions = await requestBluetoothPermissions();
  if (!hasPermissions) {
    console.warn("Permissions not granted");
    return;
  }

  // Subscribe to discovery updates
  const deviceSubscription = PosPrinter.addOnDeviceFoundListener((device) => {
    console.log("Found Printer:", device.name, "Address:", device.address); // MAC Address
  });

  // Subscribe to completion event
  const scanFinishedSubscription = PosPrinter.addOnScanFinishedListener(() => {
    console.log("Bluetooth scanning completed.");
    deviceSubscription.remove();
    scanFinishedSubscription.remove();
  });

  // Start Discovery scan
  await PosPrinter.startScan();
}
```

### 3. Connect to a Printer
Stop scanning and call `connect` using the selected printer's MAC address:

```typescript
async function connectToPrinter(macAddress: string) {
  // Stop discovery before attempting connection (important!)
  await PosPrinter.stopScan();

  const success = await PosPrinter.connect(macAddress);
  if (success) {
    console.log("Connected to POS thermal printer!");
  } else {
    console.log("Connection failed.");
  }
}
```

### 4. Print Content

#### Print Custom Text blocks
The alignment values are: `0` (Left), `1` (Center), and `2` (Right).
```typescript
async function printInvoice() {
  try {
    // 0 = Left, 1 = Center, 2 = Right
    await PosPrinter.printText("CAFE EXPRESS RECEIPT\n", 1);
    await PosPrinter.printText("------------------------\n", 1);
    await PosPrinter.printText("- Coffee ......... $3.00\n", 0);
    await PosPrinter.printText("- Espresso ....... $4.00\n", 0);
    await PosPrinter.printText("TOTAL: $7.00\n", 2);
  } catch (error) {
    console.error("Text printing failed:", error);
  }
}
```

#### Print Images
Provide a local file URI or content provider path (e.g. from photo pickers):
```typescript
async function printSelectedImage(imageUri: string) {
  try {
    // e.g. "content://media/external/images/media/123"
    await PosPrinter.printImage(imageUri);
  } catch (error) {
    console.error("Image printing failed:", error);
  }
}
```

#### Print PDF Documents
Translates the document page-by-page and streams raster monochrome bytes dynamically:
```typescript
async function printDocument(pdfUri: string) {
  try {
    // e.g. "content://com.android.providers.downloads.documents/document/456"
    await PosPrinter.printPdf(pdfUri);
  } catch (error) {
    console.error("PDF printing failed:", error);
  }
}
```

### 5. Disconnect
Disconnect when your print flow is complete:
```typescript
async function terminateSession() {
  await PosPrinter.disconnect();
  console.log("Connection terminated.");
}
```
