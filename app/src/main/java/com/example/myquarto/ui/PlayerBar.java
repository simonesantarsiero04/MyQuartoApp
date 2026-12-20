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
 * Il pannello di un giocatore. Nella partita locale è una barra orizzontale ruotata verso il lato
 * del telefono dove siede il giocatore; contro il computer e online è un pannello verticale.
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

    /**
     * @param angle 0 per il pannello verticale; 90 o -90 per la barra ruotata (giocatore seduto
     *              rispettivamente sul lato sinistro o destro del telefono)
     */
    static PlayerBar inflate(RotatedFrame container, int angle) {
        container.removeAllViews();
        container.setAngle(angle);
        int layout = angle == 0 ? R.layout.item_player_panel : R.layout.item_player_bar;
        View v = LayoutInflater.from(container.getContext()).inflate(layout, container, false);
        container.addView(v, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return new PlayerBar(v);
    }
}
