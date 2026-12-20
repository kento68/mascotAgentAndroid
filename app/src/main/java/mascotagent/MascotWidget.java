package mascotagent;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

/**
 * ホームの入口。OSのバックグラウンド起動制限に従い、操作画面を開く。
 */
public final class MascotWidget extends AppWidgetProvider {

	/**
	 * 配置されたウィジェットに設定画面を開く操作を割り当てる。
	 */
	@Override
	public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
		for (int id : ids) {
			RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.mascot_widget);
			Intent intent = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			PendingIntent open = PendingIntent.getActivity(context, 0, intent,
					PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
			views.setOnClickPendingIntent(R.id.widget_open, open);
			manager.updateAppWidget(id, views);
		}
	}
}

