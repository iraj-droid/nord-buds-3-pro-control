# Keep reflection lookup for RFCOMM channel fallback
-keep class android.bluetooth.BluetoothDevice {
    public android.bluetooth.BluetoothSocket createRfcommSocket(int);
}

# Keep protocol domain enums and models readable for debugging
-keep class com.jariones.nordbuds3pro.protocol.** { *; }
