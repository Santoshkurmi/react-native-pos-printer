import { NativeModules, NativeEventEmitter } from 'react-native';

const { PosPrinterModule } = NativeModules;

const eventEmitter = new NativeEventEmitter(PosPrinterModule);

export default {
  /**
   * Starts scanning for Bluetooth printers.
   * Discovered printers will be emitted via 'onDeviceFound' event.
   */
  startScan() {
    return PosPrinterModule.startScan();
  },

  /**
   * Stops scanning.
   */
  stopScan() {
    return PosPrinterModule.stopScan();
  },

  /**
   * Connects to a Bluetooth printer using its MAC address.
   * Resolves to true on success, false on failure.
   */
  connect(address) {
    return PosPrinterModule.connect(address);
  },

  /**
   * Disconnects from the current printer.
   */
  disconnect() {
    return PosPrinterModule.disconnect();
  },

  /**
   * Prints custom text.
   * @param text The text string to print.
   * @param alignment Align mode: 0 = Left, 1 = Center, 2 = Right.
   */
  printText(text, alignment = 0) {
    return PosPrinterModule.printText(text, alignment);
  },

  /**
   * Prints an image.
   * @param uri Local file path or content resolver URI of the image on Android.
   */
  printImage(uri) {
    return PosPrinterModule.printImage(uri);
  },

  /**
   * Prints all pages of a PDF document.
   * @param uri Local file path or content resolver URI of the PDF on Android.
   */
  printPdf(uri) {
    return PosPrinterModule.printPdf(uri);
  },

  /**
   * Subscribes to device discovery event 'onDeviceFound'.
   * @param callback Function receiving the discovered BluetoothDevice object: { name, address }.
   */
  addOnDeviceFoundListener(callback) {
    return eventEmitter.addListener('onDeviceFound', callback);
  },

  /**
   * Subscribes to scan finish event 'onScanFinished'.
   * @param callback Function triggered when Bluetooth scanning completes.
   */
  addOnScanFinishedListener(callback) {
    return eventEmitter.addListener('onScanFinished', callback);
  }
};
