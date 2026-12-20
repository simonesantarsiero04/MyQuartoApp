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
    final TextView name, clock, status;
    final PieceView piece;
    final MaterialButton quarto;

    private PlayerBar(View root) {
        this.root = root;
        card = root.findViewById(R.id.player_card);
        avatar = root.findViewById(R.id.player_avatar);
        name = root.findViewById(R.id.player_name);
        clock = root.findViewById(R.id.player_clock);
        status = root.findViewById(R.id.player_status);
        piece = root.findViewById(R.id.player_piece);
        quarto = root.findViewById(R.id.player_quarto);
    }

    static PlayerBar inflate(ViewGroup container) {
        container.removeAllViews();
        View v = LayoutInflater.from(container.getContext()).inflate(R.layout.item_player_panel, container, false);
        container.addView(v);
        return new PlayerBar(v);
    }
}
