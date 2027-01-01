package br.zapa.tv;

import android.content.*;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Resposta do Android à instalação da nova versão. */
public class InstallReceiver extends BroadcastReceiver {
  @SuppressWarnings("deprecation")
  @Override public void onReceive(Context c, Intent i) {
    int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
    if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
      if (ask != null) c.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    } else if (s != PackageInstaller.STATUS_SUCCESS && s != PackageInstaller.STATUS_FAILURE_ABORTED) {
      Toast.makeText(c, "Não deu para instalar a atualização", Toast.LENGTH_LONG).show();
    }
  }
}
