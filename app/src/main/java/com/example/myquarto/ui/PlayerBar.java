package com.example.myquarto.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.example.myquarto.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

/**
 * Il pannello verticale di un giocatore, ai lati della scacchiera (uguale in tutte le modalità).
 */
final class PlayerBar {
    final View root;
    final MaterialCardView card;
    final ImageView avatar;
    final TextView name, clock, status, reason, seriesWin, seriesLoss, seriesDraw;
    final ImageView statusIcon;
    final View series, end;
    final PieceView piece;
    final MaterialButton quarto, again, home, addFriend;

    private PlayerBar(View root) {
        this.root = root;
        card = root.findViewById(R.id.player_card);
        avatar = root.findViewById(R.id.player_avatar);
        name = root.findViewById(R.id.player_name);
        clock = root.findViewById(R.id.player_clock);
        status = root.findViewById(R.id.player_status);
        piece = root.findViewById(R.id.player_piece);
        quarto = root.findViewById(R.id.player_quarto);
        statusIcon = root.findViewById(R.id.player_status_icon);
        reason = root.findViewById(R.id.player_reason);
        series = root.findViewById(R.id.player_series);
        seriesWin = root.findViewById(R.id.series_win);
        seriesLoss = root.findViewById(R.id.series_loss);
        seriesDraw = root.findViewById(R.id.series_draw);
        end = root.findViewById(R.id.player_end);
        again = root.findViewById(R.id.player_again);
        home = root.findViewById(R.id.player_home);
        addFriend = root.findViewById(R.id.player_add_friend);
    }

    static PlayerBar inflate(ViewGroup container) {
        container.removeAllViews();
        View v = LayoutInflater.from(container.getContext()).inflate(R.layout.item_player_panel, container, false);
        container.addView(v);
        return new PlayerBar(v);
    }
}
