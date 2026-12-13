package com.example.gpsmaps;

import static android.content.ContentValues.TAG;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.MediaScannerConnection;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.preference.PreferenceManager;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.RequiresPermission;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.navigationrail.NavigationRailView;

import org.osmdroid.config.Configuration;
import org.osmdroid.events.MapListener;
import org.osmdroid.events.ScrollEvent;
import org.osmdroid.events.ZoomEvent;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements LocationListener {

    private static final int MY_PERMISSION_ACCES_FINE_LOCATION = 1 ;
    private static final int MY_PERMISSION_ACCES_COARSE_LOCATION = 2;
    private static final int MY_PERMISSION_STORAGE = 3;
    SwipeRefreshLayout swipeRefreshLayout;

    private final String[] permissions = {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.INTERNET
    };
    private TextView longitude;
    private TextView latitude;
    private TextView archivaldata;
    private TextView bestprovider;
    private TextView text_network;
    private TextView text_gps;
    private MapView osm;
    private MapController mapController;
    private Criteria criteria;
    private LocationManager locationManager;

    private  Location location;

    private Marker currentMarker;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.refreshLayout), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        swipeRefreshLayout = findViewById(R.id.refreshLayout);
        text_network = findViewById(R.id.text_network);
        text_gps = findViewById(R.id.text_gps);
        swipeRefreshLayout = findViewById(R.id.refreshLayout);

        bestprovider = findViewById(R.id.bestprovider);
        longitude = findViewById(R.id.longitude);
        latitude = findViewById(R.id.latitude);
        archivaldata = findViewById(R.id.archival_data);

        swipeRefreshLayout.setOnRefreshListener( () -> {
            swipeRefreshLayout.setRefreshing(false);
            boolean connection=isNetworkAvailable();
            if(connection){
                text_network.setText("Internet: włączony");
                text_network.setTextColor(Color.GREEN);
            }
            else{
                text_network.setText("Internet: wyłączony");
                text_network.setTextColor(Color.RED);
            }
        } );
        swipeRefreshLayout.setColorSchemeColors(Color.YELLOW);
        checkConnections();

        criteria = new Criteria();


        LocationManager locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, permissions, 1);
            return;
        }
        String bp = locationManager.getBestProvider(criteria, true);
        Log.i("AN", "onCreate: " + bp);

        bestprovider.setText(String.format("Best provider: %s", bp));


        if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 1, this);
        }
        if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0, 1, this);
        }

        osm = findViewById(R.id.osm);
        Context context = getApplicationContext();
        Configuration.getInstance().load(context, PreferenceManager.getDefaultSharedPreferences(context));

        osm.setTileSource(TileSourceFactory.MAPNIK);
        osm.setBuiltInZoomControls(true);
        osm.setMultiTouchControls(true);

        mapController = (MapController) osm.getController();
        mapController.setZoom(12);

        XYTileSource cyclOSM = new XYTileSource(
                "CyclOSM",
                0, 20, 256, ".png",
                new String[]{
                        "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/",
                        "https://b.tile-cyclosm.openstreetmap.fr/cyclosm/",
                        "https://c.tile-cyclosm.openstreetmap.fr/cyclosm/"
                },
                "© OpenStreetMap contributors, CyclOSM"
        );
        osm.setTileSource(cyclOSM);


        osm.setMapListener(new MapListener() {
            @Override
            public boolean onScroll(ScrollEvent event) {
                Log.i("GPSA", "onScroll()");
                return false;
            }
            @Override
            public boolean onZoom(ZoomEvent event) {
                Log.i("GPSA", "onZoom()");
                return false;
            }
        });

        NavigationRailView navRail = findViewById(R.id.navigation_rail);
        if (navRail != null) {
            navRail.setOnItemSelectedListener(item -> handleMenuAction(item.getItemId()));
            navRail.setOnItemReselectedListener(item -> handleMenuAction(item.getItemId()));
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        System.out.println("sad");
        return false;
    };

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        System.out.println("sad");
        return false;
    };
    private boolean handleMenuAction(int itemId) {
        if (itemId == R.id.sms) {
            sendSmsWithCoords();
            return true;
        } else if (itemId == R.id.zapisz) {
            saveMapImage();
            return true;
        } else if (itemId == R.id.udostepnij) {
            shareResults();
            return true;
        } else if (itemId == R.id.weather) {
            Toast.makeText(this, "Weather", Toast.LENGTH_SHORT).show();
            return true;
        }
        return false;
    };

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        switch (requestCode) {
            case MY_PERMISSION_ACCES_FINE_LOCATION: {
                if(permissions[0].equalsIgnoreCase(Manifest.permission.ACCESS_FINE_LOCATION) && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Log.d("GPSA", " uprawnień" + requestCode + " " + permissions[0] + grantResults[0]);
                    Log.d(TAG,"Permissions ACCESS_FINE_LOCATION was granted");
                    Toast.makeText(this, "Permissions ACCESS_FINE_LOCATION was granted", Toast.LENGTH_SHORT).show();
                    this.recreate();
                } else{
                    Log.d(TAG,"Permissions ACCESS_FINE_LOCATION denied");
                    Toast.makeText(this, "Permissions ACCESS_FINE_LOCATION denied", Toast.LENGTH_SHORT).show();
                }
                break;
            }
            case MY_PERMISSION_ACCES_COARSE_LOCATION: {
                if(permissions[0].equalsIgnoreCase(Manifest.permission.ACCESS_COARSE_LOCATION) && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Log.d("GPSA", " uprawnień" + requestCode + " " + permissions[0] + grantResults[0]);
                    Log.d(TAG,"Permissions ACCES_COARSE_LOCATION was granted");
                    Toast.makeText(this, "Permissions ACCES_COARSE_LOCATION was granted", Toast.LENGTH_SHORT).show();
                    this.recreate();
                } else{
                    Log.d(TAG,"Permissions ACCES_COARSE_LOCATION denied");
                    Toast.makeText(this, "Permissions ACCES_COARSE_LOCATION denied", Toast.LENGTH_SHORT).show();
                }
                break;
            }
            case MY_PERMISSION_STORAGE: {
                if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    saveMapImage();
                } else {
                    Toast.makeText(this, "Brak zgody na zapis plików", Toast.LENGTH_SHORT).show();
                }
                break;
            }
        }
    }

    @RequiresPermission(Manifest.permission.ACCESS_NETWORK_STATE)
    private boolean isNetworkAvailable() {
        ConnectivityManager connectivityManager
                = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo activeNetworkInfo = connectivityManager != null ? connectivityManager.getActiveNetworkInfo() : null;
        return activeNetworkInfo != null && activeNetworkInfo.isConnected();
    }

    private void updateMap(Location location) {
        if (location == null) return;

        double latitudeD = location.getLatitude();
        double longitudeD = location.getLongitude();

        latitude.setText(String.format("Latitude: %s", latitudeD));
        longitude.setText(String.format("Longitude: %s", longitudeD));
        archivaldata.setText(String.format("%s %s   :   %s\n", archivaldata.getText(), latitudeD, longitudeD));

        if (osm != null && mapController != null) {
            GeoPoint newPoint = new GeoPoint(latitudeD, longitudeD);
            addMarkerToMap(newPoint);
            mapController.animateTo(newPoint);
        }
    }
    public void addMarkerToMap (GeoPoint center){
        Marker marker = new Marker(osm);
        marker.setPosition(center);
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        marker.setIcon(getResources().getDrawable(R.drawable.marker));
        osm.getOverlays().clear();
        osm.getOverlays().add(marker);
        osm.invalidate();
        marker.setTitle("My position");
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {

        this.location = location;
        updateMap(location);

        Toast.makeText(this, "Location updated", Toast.LENGTH_SHORT).show();
    }

    private void checkConnections() {
        boolean internet = isNetworkAvailable();
        text_network.setText(internet ? "Internet: włączony" : "Internet: wyłączony");
        text_network.setTextColor(internet ? Color.GREEN : Color.RED);


        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        if (lm != null) {
            boolean gps = lm.isProviderEnabled(LocationManager.GPS_PROVIDER);

            text_gps.setText(gps ? "GPS: włączony" : "GPS: wyłączony");

            text_gps.setTextColor(
                    gps ? Color.GREEN : Color.RED
            );
        }

    }

    private void sendSmsWithCoords() {
        if (location == null) {
            Toast.makeText(this, "Brak lokalizacji", Toast.LENGTH_SHORT).show();
            return;
        }
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_PHONE);
        input.setHint("Numer telefonu");

        new AlertDialog.Builder(this)
                .setTitle("Wyślij SMS z koordynatami")
                .setView(input)
                .setPositiveButton("Dalej", (dialog, which) -> {
                    Intent sms = new Intent(Intent.ACTION_SENDTO,
                            Uri.parse("smsto:" + input.getText().toString().trim()));
                    sms.putExtra("sms_body",
                            String.format(Locale.US, "%.7f, %.7f",
                                    location.getLatitude(), location.getLongitude()));
                    try {
                        startActivity(sms);
                    } catch (ActivityNotFoundException e) {
                        Toast.makeText(this, "Brak aplikacji do SMS", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private Bitmap captureMap() {
        Bitmap bmp = Bitmap.createBitmap(osm.getWidth(), osm.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(Color.WHITE);
        osm.draw(canvas);
        return bmp;
    }
    private void saveMapImage() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && ActivityCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, MY_PERMISSION_STORAGE);
            return;
        }
        try {
            saveBitmapToGallery(captureMap());
            Toast.makeText(this, "Zapisano zdjęcie mapy: Pictures/GPSMaps", Toast.LENGTH_LONG).show();
        } catch (IOException e) {
            Toast.makeText(this, "Błąd zapisu: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void saveBitmapToGallery(Bitmap bmp) throws IOException {
        String name = "map_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".png";

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/GPSMaps");
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IOException("Nie można utworzyć pliku");
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os == null) throw new IOException("Nie można otworzyć pliku");
                bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            }
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES), "GPSMaps");
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("Nie można utworzyć katalogu");
            File file = new File(dir, name);
            try (FileOutputStream fos = new FileOutputStream(file)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
            }
            MediaScannerConnection.scanFile(this, new String[]{file.getAbsolutePath()}, null, null);
        }
    }
    private void shareResults() {
        if (location == null) {
            Toast.makeText(this, "Brak lokalizacji", Toast.LENGTH_SHORT).show();
            return;
        }
        String coords = String.format(Locale.US, "%.7f, %.7f",
                location.getLatitude(), location.getLongitude());

        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_TEXT, coords);
        startActivity(Intent.createChooser(share, "Udostępnij wyniki"));
    }

}